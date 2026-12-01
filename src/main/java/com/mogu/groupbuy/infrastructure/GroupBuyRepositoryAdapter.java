package com.mogu.groupbuy.infrastructure;

import com.mogu.common.post.PostId;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupBuyRepository;
import org.springframework.stereotype.Repository;

@Repository
public class GroupBuyRepositoryAdapter implements GroupBuyRepository {
    private final JpaGroupBuyRepository repository;
    private final GroupBuyMapper mapper = new GroupBuyMapper();

    public GroupBuyRepositoryAdapter(JpaGroupBuyRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean existsByPostId(PostId postId) {
        return repository.existsByPostId(postId.value());
    }

    @Override
    public void save(GroupBuy groupBuy) {
        GroupBuyJpaEntity saved = repository.saveAndFlush(mapper.toJpaEntity(groupBuy));
        groupBuy.markPersisted(saved.version());
    }
}
