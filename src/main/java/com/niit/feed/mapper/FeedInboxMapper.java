package com.niit.feed.mapper;

import com.niit.feed.model.FeedInbox;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface FeedInboxMapper {

    @Insert("INSERT INTO feed_inbox (user_id, post_id, from_user_id) VALUES (#{userId}, #{postId}, #{fromUserId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FeedInbox inbox);

    void batchInsert(@Param("list") List<FeedInbox> list);

    List<FeedInbox> findByUserId(@Param("userId") Long userId,
                                 @Param("cursor") Long cursor,
                                 @Param("size") int size);
}
