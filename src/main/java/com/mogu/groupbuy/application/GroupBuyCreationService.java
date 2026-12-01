package com.mogu.groupbuy.application;

import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.groupbuy.GroupId;
import com.mogu.groupbuy.domain.GroupBuy;
import com.mogu.groupbuy.domain.GroupBuyRepository;
import com.mogu.groupbuy.domain.GroupType;
import com.mogu.groupbuy.domain.Participation;
import com.mogu.groupbuy.domain.ParticipationRepository;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GroupBuyCreationService {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyCreationService.class);
    private final GroupBuyRepository groups;
    private final ParticipationRepository participations;
    private final Clock clock;

    public GroupBuyCreationService(
            GroupBuyRepository groups,
            ParticipationRepository participations,
            @Qualifier("groupBuyClock") Clock clock) {
        this.groups = groups;
        this.participations = participations;
        this.clock = clock;
    }

    @Transactional
    public void createForRecruitmentPost(RecruitmentPostCreated event) {
        if (event.type() == RecruitmentPostCreated.PostType.SUBSCRIPTION) {
            log.warn("Skipping subscription recruitment post: postId={}", event.postId());
            return;
        }
        if (groups.existsByPostId(event.postId())) {
            return;
        }
        GroupId groupId = new GroupId(UUID.randomUUID());
        GroupBuy group = GroupBuy.createForPost(
                groupId, GroupType.valueOf(event.type().name()), event.authorId(), event.postId(), event.createdAt());
        Participation host = Participation.joinAsHost(
                UUID.randomUUID(), groupId, event.authorId(), event.postId(), event.createdAt(), clock.instant());
        groups.save(group);
        participations.save(host);
    }
}
