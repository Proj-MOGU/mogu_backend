package com.mogu.groupbuy.infrastructure;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupStatus;
import com.mogu.groupbuy.domain.GroupType;

final class GroupBuyMapper {
    GroupBuy toDomain(GroupBuyJpaEntity entity) {
        return GroupBuy.reconstitute(
                new GroupId(entity.id()),
                GroupType.valueOf(entity.type()),
                new MemberId(entity.hostMemberId()),
                entity.postId() == null ? null : new PostId(entity.postId()),
                GroupStatus.valueOf(entity.status()),
                entity.createdAt(),
                entity.version());
    }

    GroupBuyJpaEntity toJpaEntity(GroupBuy domain) {
        return new GroupBuyJpaEntity(
                domain.id().value(),
                domain.type().name(),
                domain.hostId().value(),
                domain.postId() == null ? null : domain.postId().value(),
                domain.status().name(),
                domain.createdAt(),
                domain.version());
    }
}
