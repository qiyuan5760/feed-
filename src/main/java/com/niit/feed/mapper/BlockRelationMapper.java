package com.niit.feed.mapper;

import com.niit.feed.model.BlockRelation;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 屏蔽关系 Mapper
 * Day 4-a: 使用注解方式实现（简单 CRUD，无需 XML）
 */
@Mapper
public interface BlockRelationMapper {

    @Insert("INSERT INTO block_relation (user_id, target_user_id) VALUES (#{userId}, #{targetUserId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(BlockRelation relation);

    @Delete("DELETE FROM block_relation WHERE user_id = #{userId} AND target_user_id = #{targetUserId}")
    int delete(BlockRelation relation);

    @Select("SELECT target_user_id FROM block_relation WHERE user_id = #{userId}")
    List<Long> findBlockedUserIds(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) > 0 FROM block_relation WHERE user_id = #{userId} AND target_user_id = #{targetUserId}")
    boolean isBlocked(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);
}
