# Feed 流系统 — VM 端执行手册

> 本文档汇总了需要在 openEuler VM 上执行的所有操作步骤。
> 适用角色：测试工程师

---

## 前置条件

确保以下服务已启动：
```bash
# 1. Docker 容器（MySQL 主从）
cd ~/feed-system
docker-compose up -d              # 仅主库
docker-compose --profile day3 up -d  # 主从（Day3+）

# 2. Spring Boot 应用
cd ~/feed-system
mvn spring-boot:run
# 或者在 IDE 中运行 FeedApplication
```

验证服务：
```bash
curl http://localhost:8080/
# 应返回 200
```

---

## Step 1: 数据库 Schema 迁移（Day 4 新增字段）

```bash
# 先检查当前表结构
docker exec -i feed-mysql-master mysql -uroot -p123456 feed_db -e "DESCRIBE feed_post; DESCRIBE feed_inbox;"

# 执行迁移（添加 visible_until 和 is_pinned 列）
docker exec -i feed-mysql-master mysql --default-character-set=utf8mb4 -uroot -p123456 feed_db < sql/schema-day4-migration.sql
```

验证：
```bash
docker exec -i feed-mysql-master mysql -uroot -p123456 feed_db -e "
  SELECT COLUMN_NAME, DATA_TYPE, COLUMN_DEFAULT
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA='feed_db' AND TABLE_NAME IN ('feed_post','feed_inbox')
  ORDER BY TABLE_NAME, ORDINAL_POSITION;
"
```

---

## Step 2: 停止并重新编译应用

代码修改后需要重新编译：
```bash
# 在项目根目录
mvn clean package -DskipTests

# 重启 Spring Boot
java -jar target/feed-system-1.0.0.jar
# 或在 IDE 中重新运行
```

---

## Step 3: 加载压测数据

```bash
# ⚠️ 此操作会清空所有旧数据
docker exec -i feed-mysql-master mysql --default-character-set=utf8mb4 -uroot -p123456 feed_db < sql/stress-test-data.sql
```

验证数据量：
```bash
docker exec -i feed-mysql-master mysql -uroot -p123456 feed_db -e "
  SELECT '用户数' AS metric, COUNT(*) FROM user
  UNION ALL SELECT '普通用户', COUNT(*) FROM user WHERE is_big_v=0
  UNION ALL SELECT '大V', COUNT(*) FROM user WHERE is_big_v=1
  UNION ALL SELECT '关注关系', COUNT(*) FROM follow_relation
  UNION ALL SELECT '帖子数', COUNT(*) FROM feed_post
  UNION ALL SELECT 'inbox记录', COUNT(*) FROM feed_inbox
  UNION ALL SELECT 'outbox记录', COUNT(*) FROM feed_outbox;
"
```

预期结果：
| metric | 预期 |
|--------|------|
| 用户数 | ~106 |
| 普通用户 | ~100 |
| 大V | 5 |
| 关注关系 | ~2500 |
| 帖子数 | ~320 |

---

## Step 4: 安装 JMeter（如未安装）

```bash
# 检查是否已安装
jmeter --version 2>/dev/null || echo "JMeter 未安装"

# 如未安装：
# 1. 下载: wget https://dlcdn.apache.org//jmeter/binaries/apache-jmeter-5.6.3.tgz
# 2. 解压: tar -xzf apache-jmeter-5.6.3.tgz
# 3. 运行: ./apache-jmeter-5.6.3/bin/jmeter
```

---

## Step 5: 执行 JMeter 压测（3 个场景）

### 场景A：混合压测（20线程 × 50循环）

```bash
# CLI 模式运行（推荐，节省资源）
jmeter -n -t jmeter/feed-stress-test.jmx \
  -l results-scenario-a.jtl \
  -e -o report-scenario-a
```

启用：场景A-混合压测 (enabled="true")
记录指标：
- 总请求数
- 发帖 TPS
- Timeline QPS
- P50 / P95 / P99 响应时间
- 错误率

### 场景B：大V发帖专项（5线程 × 10循环）

修改 JMX 文件或使用 GUI 模式：
- 禁用场景A和C
- 启用场景B-大V发帖 (enabled="true")

```bash
jmeter -n -t jmeter/feed-stress-test.jmx \
  -l results-scenario-b.jtl \
  -e -o report-scenario-b
```

记录指标：
- 单次发帖耗时
- 数据库写入行数（大V应只写1行 outbox）

### 场景C：纯读取压测（50线程 × 100循环）

修改 JMX 文件或使用 GUI 模式：
- 禁用场景A和B
- 启用场景C-纯读取

```bash
jmeter -n -t jmeter/feed-stress-test.jmx \
  -l results-scenario-c.jtl \
  -e -o report-scenario-c
```

记录指标：
- 主库 TPS / 从库 QPS
- 主从延迟
- 发帖后5秒内是否读到新帖

---

## Step 6: 索引优化前 EXPLAIN 分析

```bash
docker exec -i feed-mysql-master mysql --default-character-set=utf8mb4 -uroot -p123456 feed_db < sql/index-optimization.sql
```

重点关注 4 个查询的 EXPLAIN 输出，记录：

| 查询 | type | key | rows | Extra |
|------|------|-----|------|-------|
| Query1: Feed流读取 | | | | |
| Query2: 大V发件箱 | | | | |
| Query3: 补拉遗漏帖 | | | | |
| Query4: 活跃粉丝 | | | | |

---

## Step 7: 创建优化索引

```bash
docker exec -i feed-mysql-master mysql --default-character-set=utf8mb4 -uroot -p123456 feed_db << 'SQL'
USE feed_db;

-- 优化1: feed_inbox 置顶排序支持
ALTER TABLE feed_inbox ADD INDEX idx_user_pinned_created (user_id, is_pinned DESC, created_at DESC);

-- 优化2: feed_inbox 覆盖索引（减少回表）
ALTER TABLE feed_inbox ADD INDEX idx_user_pinned_created_from (user_id, is_pinned DESC, created_at DESC, from_user_id, post_id);

-- 优化3: follow_relation 粉丝查询优化
ALTER TABLE follow_relation ADD INDEX idx_target_user (target_user_id, user_id);

-- 优化4: user 活跃时间索引
ALTER TABLE user ADD INDEX idx_last_active (last_active_at);

-- 验证
SHOW INDEX FROM feed_inbox;
SHOW INDEX FROM follow_relation;
SQL
```

---

## Step 8: 优化后对比

重新执行 EXPLAIN 和压测场景C，对比数据填入报告。

---

## Step 9: 填写压测报告

填写 `docs/stress-test-report.md`（Markdown版本）或 `压测报告【测试工程师】-模板.docx`。

关键分析问题：
1. 系统瓶颈在哪？（CPU/内存/磁盘IO/网络IO）
2. 用户量增长10倍后哪个环节先崩溃？
3. 推模式和拉模式的写放大差距有多大？
4. 读写分离带来的收益有多大？
5. 架构演进建议（缓存/异步/分库分表）
