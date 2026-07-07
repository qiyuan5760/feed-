-- ========================================
-- Day1 建表练习模板
--
-- 提示：搜索 TODO 完成填空
-- 完成后执行：docker exec -i feed-mysql-master mysql -uroot -p123456 feed_db < schema.sql
-- ========================================

CREATE DATABASE IF NOT EXISTS feed_db DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE feed_db;

-- ----------------------------------------
-- 1. 用户表
-- 提示：主键用 BIGINT AUTO_INCREMENT
-- ----------------------------------------
CREATE TABLE `user` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT,
    `name`           VARCHAR(64)  NOT NULL COMMENT '昵称',
    `avatar`         VARCHAR(255) DEFAULT '' COMMENT '头像URL',
    `is_big_v`       TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '0=普通 1=大V',
    `follower_count` INT          NOT NULL DEFAULT 0 COMMENT '粉丝数',
    `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ----------------------------------------
-- 2. 关注关系表
-- ----------------------------------------
CREATE TABLE `follow_relation` (
    `id`              BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`         BIGINT   NOT NULL COMMENT '关注者',
    `target_user_id`  BIGINT   NOT NULL COMMENT '被关注者',
    `created_at`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_target` (`user_id`, `target_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='关注关系表';

-- ----------------------------------------
-- 3. 屏蔽关系表
-- ----------------------------------------
CREATE TABLE `block_relation` (
    `id`              BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`         BIGINT   NOT NULL COMMENT '屏蔽者',
    `target_user_id`  BIGINT   NOT NULL COMMENT '被屏蔽者',
    `created_at`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_target` (`user_id`, `target_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='屏蔽关系表';

-- ----------------------------------------
-- 4. 动态主表
-- ----------------------------------------
CREATE TABLE `feed_post` (
    `id`            BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`       BIGINT   NOT NULL COMMENT '发帖用户',
    `content`       TEXT     NOT NULL COMMENT '动态内容',
    `like_count`    INT      NOT NULL DEFAULT 0,
    `comment_count` INT      NOT NULL DEFAULT 0,
    `created_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_created` (`user_id`, `created_at` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='动态主表';

-- ----------------------------------------
-- 5. 收件箱（推模式）
-- ----------------------------------------
CREATE TABLE `feed_inbox` (
    `id`           BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`      BIGINT   NOT NULL COMMENT '接收者（谁的收件箱）',
    `post_id`      BIGINT   NOT NULL COMMENT '动态ID',
    `from_user_id` BIGINT   NOT NULL COMMENT '发帖者',
    `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_created` (`user_id`, `created_at` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='收件箱（推模式）';

-- ----------------------------------------
-- 6. 发件箱（拉模式-大V专用）
-- ----------------------------------------
CREATE TABLE `feed_outbox` (
    `id`         BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`    BIGINT   NOT NULL COMMENT '发帖者（大V本人）',
    `post_id`    BIGINT   NOT NULL COMMENT '动态ID',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_user_created` (`user_id`, `created_at` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='发件箱（拉模式-大V专用）';
