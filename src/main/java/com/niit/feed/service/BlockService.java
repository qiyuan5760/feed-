package com.niit.feed.service;

import com.niit.feed.mapper.BlockRelationMapper;
import com.niit.feed.model.BlockRelation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 屏蔽服务
 * Day 4-a: 需求变更 — 屏蔽/取消屏蔽用户，查询屏蔽列表
 */
@Service
public class BlockService {

    private static final Logger log = LoggerFactory.getLogger(BlockService.class);

    private final BlockRelationMapper blockMapper;

    public BlockService(BlockRelationMapper blockMapper) {
        this.blockMapper = blockMapper;
    }

    @Transactional
    public Map<String, Object> blockUser(Long userId, Long targetUserId) {
        BlockRelation relation = new BlockRelation();
        relation.setUserId(userId);
        relation.setTargetUserId(targetUserId);
        blockMapper.insert(relation);
        log.info("用户 {} 屏蔽了用户 {}", userId, targetUserId);
        return Map.of("ok", true);
    }

    @Transactional
    public Map<String, Object> unblockUser(Long userId, Long targetUserId) {
        BlockRelation relation = new BlockRelation();
        relation.setUserId(userId);
        relation.setTargetUserId(targetUserId);
        blockMapper.delete(relation);
        log.info("用户 {} 取消屏蔽了用户 {}", userId, targetUserId);
        return Map.of("ok", true);
    }

    /**
     * 获取用户屏蔽的所有 target_user_id
     * 用于 Timeline 过滤
     */
    public Set<Long> getBlockedUserIds(Long userId) {
        List<Long> blockedIds = blockMapper.findBlockedUserIds(userId);
        return new HashSet<>(blockedIds);
    }

    public List<Long> getBlockedUserList(Long userId) {
        return blockMapper.findBlockedUserIds(userId);
    }

    public boolean isBlocked(Long userId, Long targetUserId) {
        return blockMapper.isBlocked(userId, targetUserId);
    }
}
