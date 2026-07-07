package com.niit.feed.controller;

import com.niit.feed.service.BlockService;
import com.niit.feed.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 屏蔽功能控制器
 * Day 4-a: 需求变更 — 前端已调用 /api/block 端点
 */
@RestController
@RequestMapping("/api")
public class BlockController {

    private final BlockService blockService;
    private final UserService userService;

    public BlockController(BlockService blockService, UserService userService) {
        this.blockService = blockService;
        this.userService = userService;
    }

    /**
     * 屏蔽 / 取消屏蔽用户
     * 前端调用: POST /api/block  body: { targetUserId, action? }
     * action="unblock" 时取消屏蔽，否则屏蔽
     */
    @PostMapping("/block")
    public Map<String, Object> blockOrUnblock(@RequestBody Map<String, Object> body) {
        Long userId = userService.getCurrentUserId();
        Long targetUserId = Long.valueOf(body.get("targetUserId").toString());
        String action = body.get("action") != null ? body.get("action").toString() : "block";

        if ("unblock".equals(action)) {
            return blockService.unblockUser(userId, targetUserId);
        }
        return blockService.blockUser(userId, targetUserId);
    }

    /**
     * 查询当前用户的屏蔽列表
     */
    @GetMapping("/block/list")
    public List<Long> getBlockList() {
        Long userId = userService.getCurrentUserId();
        return blockService.getBlockedUserList(userId);
    }
}
