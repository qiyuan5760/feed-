package com.niit.feed.task;

import com.niit.feed.mapper.FeedPostMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时清理任务
 * Day 4-a: 每小时清理已过期的帖子（visible_until < NOW()）
 */
@Component
public class FeedCleanupTask {

    private static final Logger log = LoggerFactory.getLogger(FeedCleanupTask.class);

    private final FeedPostMapper postMapper;

    public FeedCleanupTask(FeedPostMapper postMapper) {
        this.postMapper = postMapper;
    }

    /**
     * 每小时执行一次，删除已过期的帖子
     */
    @Scheduled(fixedRate = 3600000)
    public void cleanExpiredPosts() {
        int deleted = postMapper.deleteExpiredVisiblePosts();
        if (deleted > 0) {
            log.info("定时清理: 删除 {} 条已过期帖子", deleted);
        }
    }
}
