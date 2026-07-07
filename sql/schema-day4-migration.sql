-- ========================================
-- Day4 需求变更 — Schema 迁移脚本
-- 用途：为 feed_post 添加 visible_until，feed_inbox 添加 is_pinned
-- 执行：docker exec -i feed-mysql-master mysql -uroot -p123456 feed_db < schema-day4-migration.sql
-- ========================================

USE feed_db;

-- 1. 为 feed_post 添加三日可见性字段
-- 如果字段已存在会自动跳过（MySQL 不支持 IF NOT EXISTS for columns，需手动检查）
ALTER TABLE feed_post
    ADD COLUMN `visible_until` DATETIME DEFAULT NULL COMMENT '帖子可见截止时间（72小时后）';

-- 2. 为 feed_inbox 添加置顶字段
ALTER TABLE feed_inbox
    ADD COLUMN `is_pinned` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '0=未置顶 1=已置顶';

-- 3. 为 feed_post 添加 visible_until 索引（与现有 idx_user_created 配合）
ALTER TABLE feed_post
    ADD INDEX `idx_user_created_visible` (`user_id`, `created_at` DESC, `visible_until`);

-- 验证
DESCRIBE feed_post;
DESCRIBE feed_inbox;
