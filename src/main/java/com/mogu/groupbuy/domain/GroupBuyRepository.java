package com.mogu.groupbuy.domain;

import com.mogu.common.post.PostId;

public interface GroupBuyRepository {
    boolean existsByPostId(PostId postId);

    void save(GroupBuy groupBuy);
}
