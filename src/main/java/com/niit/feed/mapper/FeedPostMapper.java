package com.niit.feed.mapper;

import com.niit.feed.model.FeedPost;
import org.apache.ibatis.annotations.*;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface FeedPostMapper {

    @Insert("INSERT INTO feed_post (user_id, content, visible_until) VALUES (#{userId}, #{content}, #{visibleUntil})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(FeedPost post);

    @Delete("DELETE FROM feed_post WHERE visible_until IS NOT NULL AND visible_until < NOW()")
    int deleteExpiredVisiblePosts();

    @Select("SELECT * FROM feed_post WHERE id = #{id} AND (visible_until IS NULL OR visible_until > NOW())")
    FeedPost findByIdVisible(Long id);

    @Select("SELECT * FROM feed_post WHERE id = #{id}")
    FeedPost findById(Long id);

    @Select("SELECT p.*, u.name AS user_name FROM feed_post p JOIN `user` u ON p.user_id = u.id WHERE p.id = #{id}")
    FeedPost findByIdWithUser(Long id);

    @Select("SELECT * FROM feed_post WHERE user_id = #{userId} ORDER BY created_at DESC")
    List<FeedPost> findByUserId(Long userId);

    /** Day3 补拉：拉取关注大V在指定时间之后发的帖（用于非活跃用户上线补拉） */
    List<FeedPost> findMissedPosts(@Param("userId") Long userId,
                                    @Param("followedUserIds") List<Long> followedUserIds,
                                    @Param("since") LocalDateTime since,
                                    @Param("size") int size);
}
