package com.niit.feed.model;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class FeedOutbox {
    private Long id;
    private Long userId;
    private Long postId;
    private LocalDateTime createdAt;

    // JOIN query filled fields
    private String content;
    private String userName;

    // Non-persistent, used in timeline merge
    private String source;
}
