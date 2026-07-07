package com.niit.feed.service;

import com.niit.feed.mapper.FeedInboxMapper;
import com.niit.feed.mapper.FeedOutboxMapper;
import com.niit.feed.mapper.FeedPostMapper;
import com.niit.feed.mapper.FollowRelationMapper;
import com.niit.feed.mapper.UserMapper;
import com.niit.feed.model.FeedInbox;
import com.niit.feed.model.FeedOutbox;
import com.niit.feed.model.FeedPost;
import com.niit.feed.model.FollowRelation;
import com.niit.feed.model.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FeedService {

    private static final Logger log = LoggerFactory.getLogger(FeedService.class);

    /** 大V门槛：粉丝数达到此值自动切换为拉模式 */
    private static final int BIG_V_THRESHOLD = 100;

    /** 补拉窗口：用户超过此时间（小时）未活跃，需要从大V发件箱补拉 */
    private static final int CATCHUP_HOURS = 24;

    private final FeedPostMapper postMapper;
    private final FeedInboxMapper inboxMapper;
    private final FeedOutboxMapper outboxMapper;
    private final FollowRelationMapper followMapper;
    private final UserMapper userMapper;
    private final UserService userService;
    private final BlockService blockService;

    public FeedService(FeedPostMapper postMapper,
                       FeedInboxMapper inboxMapper,
                       FeedOutboxMapper outboxMapper,
                       FollowRelationMapper followMapper,
                       UserMapper userMapper,
                       UserService userService,
                       BlockService blockService) {
        this.postMapper = postMapper;
        this.inboxMapper = inboxMapper;
        this.outboxMapper = outboxMapper;
        this.followMapper = followMapper;
        this.userMapper = userMapper;
        this.userService = userService;
        this.blockService = blockService;
    }

    public int getBigVThreshold() {
        return BIG_V_THRESHOLD;
    }

    /**
     * 发帖（推拉结合）：
     * - 普通用户 → 推模式：写入所有粉丝的 feed_inbox
     * - 大V → 拉模式：只写 feed_outbox，粉丝来拉取
     *
     * 1. 写入 feed_post
     * 2. 判断是否大V
     * 3. 推模式：查粉丝列表 → 批量写入 feed_inbox
     *    拉模式：写入 feed_outbox
     */
    @Transactional
    public FeedPost createPost(Long userId, String content) {
        // 第 1 步：写入 feed_post
        FeedPost post = new FeedPost();
        post.setUserId(userId);
        post.setContent(content);
        // Day4-a: 设置三日后可见性（普通用户帖子 72 小时后自动隐藏）
        post.setVisibleUntil(LocalDateTime.now().plusHours(72));
        postMapper.insert(post);
        log.info("发帖成功: postId={}, userId={}", post.getId(), userId);

        // 第 2 步：判断是否大V
        User user = userMapper.findById(userId);
        boolean isBigV = user != null && user.getIsBigV();

        if (isBigV) {
            // 拉模式：只写发件箱，不推送给粉丝
            FeedOutbox outbox = new FeedOutbox();
            outbox.setUserId(userId);
            outbox.setPostId(post.getId());
            outboxMapper.insert(outbox);
            log.info("大V发帖(拉模式): postId={}, userId={}, 不推送到粉丝收件箱", post.getId(), userId);
            post.setSource("pull");
        } else {
            // 推模式：写入所有粉丝的收件箱
            List<Long> followerIds = followMapper.findFollowerIds(userId);
            followerIds.add(userId); // 自己也能看到
            log.info("粉丝数: {}, 收件箱写入量: {}", followerIds.size() - 1, followerIds.size());

            List<FeedInbox> inboxList = new ArrayList<>();
            for (Long followerId : followerIds) {
                FeedInbox inbox = new FeedInbox();
                inbox.setUserId(followerId);
                inbox.setPostId(post.getId());
                inbox.setFromUserId(userId);
                inboxList.add(inbox);
            }
            inboxMapper.batchInsert(inboxList);
            log.info("收件箱写入完成: postId={}, 写入{}条", post.getId(), inboxList.size());
            post.setSource("push");
        }

        post.setUserName(user != null ? user.getName() : "未知");
        return post;
    }

    /**
     * 读收件箱（推模式）
     */
    public Map<String, Object> getInbox(Long userId, Long cursor, int size) {
        List<FeedInbox> list = inboxMapper.findByUserId(userId, cursor, size + 1);
        boolean hasMore = list.size() > size;
        if (hasMore) {
            list = list.subList(0, size);
        }
        Long nextCursor = hasMore ? list.get(list.size() - 1).getId() : null;

        Map<String, Object> result = new HashMap<>();
        result.put("list", list);
        result.put("hasMore", hasMore);
        result.put("nextCursor", nextCursor);
        return result;
    }

    /**
     * 推拉结合 Timeline（Day3 核心）
     *
     * 流程：
     * 1. 读收件箱（推模式内容 — 来自普通用户的帖）
     * 2. 判断用户是否活跃
     *    - 活跃用户：只拉关注大V最近新帖
     *    - 非活跃用户（>24h未上线）：补拉缺失的大V帖
     * 3. 合并去重，按时间排序
     */
    public Map<String, Object> getTimeline(Long userId, Long cursor, int size) {
        // Day4-a: 获取屏蔽列表，用于过滤
        Set<Long> blockedUserIds = blockService.getBlockedUserIds(userId);

        // 1. 读收件箱（推模式）
        List<FeedInbox> inboxList = inboxMapper.findByUserId(userId, cursor, size + 1);

        // 2. 拉模式：获取关注的大V列表，从发件箱拉取
        List<FeedOutbox> pullList = new ArrayList<>();
        List<FollowRelation> following = followMapper.findByUserId(userId);
        List<Long> bigVIds = new ArrayList<>();
        for (FollowRelation f : following) {
            Long targetId = f.getTargetUserId();
            // Day4-a: 跳过被屏蔽的大V
            if (blockedUserIds.contains(targetId)) {
                continue;
            }
            User targetUser = userMapper.findById(targetId);
            if (targetUser != null && targetUser.getIsBigV()) {
                bigVIds.add(targetId);
            }
        }
        log.debug("关注的大V(已过滤屏蔽): {}", bigVIds);

        // 从每个大V的发件箱拉最新帖
        for (Long bigVId : bigVIds) {
            List<FeedOutbox> outboxItems = outboxMapper.findByUserId(bigVId, null, 5);
            for (FeedOutbox item : outboxItems) {
                item.setSource("pull");
            }
            pullList.addAll(outboxItems);
        }

        // 3. 合并 + 去重 + 排序
        Set<Long> seenPostIds = new HashSet<>();
        List<Map<String, Object>> merged = new ArrayList<>();

        for (FeedInbox inbox : inboxList) {
            // Day4-a: 过滤被屏蔽用户的帖子
            if (blockedUserIds.contains(inbox.getFromUserId())) {
                continue;
            }
            // Day4-a: 过滤已过期的帖子（三日可见）
            if (inbox.getVisibleUntil() != null &&
                inbox.getVisibleUntil().isBefore(LocalDateTime.now())) {
                continue;
            }
            seenPostIds.add(inbox.getPostId());
            Map<String, Object> item = new HashMap<>();
            item.put("id", inbox.getId());
            item.put("postId", inbox.getPostId());
            item.put("userId", inbox.getFromUserId());
            item.put("userName", inbox.getFromUserName());
            item.put("content", inbox.getContent());
            item.put("createdAt", inbox.getCreatedAt());
            item.put("source", "push");
            item.put("isPinned", inbox.getIsPinned() != null && inbox.getIsPinned());
            item.put("sortKey", inbox.getCreatedAt());
            merged.add(item);
        }

        for (FeedOutbox outbox : pullList) {
            // 去重：如果已在 inbox 中出现则跳过
            if (seenPostIds.contains(outbox.getPostId())) {
                continue;
            }
            Map<String, Object> item = new HashMap<>();
            item.put("id", outbox.getId());
            item.put("postId", outbox.getPostId());
            item.put("userId", outbox.getUserId());
            item.put("userName", outbox.getUserName());
            item.put("content", outbox.getContent());
            item.put("createdAt", outbox.getCreatedAt());
            item.put("source", outbox.getSource() != null ? outbox.getSource() : "pull");
            item.put("isPinned", false);
            item.put("sortKey", outbox.getCreatedAt());
            merged.add(item);
        }

        // Day4-a: 按置顶优先 + 时间倒序
        merged.sort((a, b) -> {
            boolean pinnedA = (boolean) a.getOrDefault("isPinned", false);
            boolean pinnedB = (boolean) b.getOrDefault("isPinned", false);
            if (pinnedA != pinnedB) {
                return pinnedA ? -1 : 1;
            }
            java.time.LocalDateTime ta = (java.time.LocalDateTime) a.get("sortKey");
            java.time.LocalDateTime tb = (java.time.LocalDateTime) b.get("sortKey");
            return tb.compareTo(ta);
        });

        // 游标分页
        boolean hasMore = merged.size() > size;
        if (hasMore) {
            merged = merged.subList(0, size);
        }
        Long nextCursor = hasMore && !merged.isEmpty()
                ? (Long) merged.get(merged.size() - 1).get("id") : null;

        Map<String, Object> result = new HashMap<>();
        result.put("list", merged);
        result.put("hasMore", hasMore);
        result.put("nextCursor", nextCursor);
        return result;
    }

    /**
     * 粉丝数达标时自动提升为大V
     */
    @Transactional
    public void promoteToBigV(Long userId) {
        userMapper.promoteToBigV(userId);
        log.info("用户晋升为大V: userId={}", userId);
    }

    /**
     * 写扩散统计（调试面板用）
     */
    public Map<String, Object> getFanoutStats(Long userId) {
        User user = userMapper.findById(userId);
        boolean isBigV = user != null && user.getIsBigV();
        int followerCount = user != null ? user.getFollowerCount() : 0;

        Map<String, Object> stats = new HashMap<>();
        stats.put("lastPostFanoutCount", isBigV ? 1 : followerCount);
        stats.put("mode", isBigV ? "pull" : "push");
        stats.put("isBigV", isBigV);
        return stats;
    }
}
