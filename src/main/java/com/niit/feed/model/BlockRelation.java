package com.niit.feed.model;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 屏蔽关系模型
 * Day 4-a: 需求变更 — 用户可以选择屏蔽其他用户
 */
@Data
public class BlockRelation {
    private Long id;
    private Long userId;        // 屏蔽者
    private Long targetUserId;  // 被屏蔽者
    private LocalDateTime createdAt;
}
