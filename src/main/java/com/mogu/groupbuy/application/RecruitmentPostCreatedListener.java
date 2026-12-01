package com.mogu.groupbuy.application;

import com.mogu.common.event.RecruitmentPostCreated;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class RecruitmentPostCreatedListener {
    private final GroupBuyCreationService service;

    public RecruitmentPostCreatedListener(GroupBuyCreationService service) {
        this.service = service;
    }

    @EventListener
    public void onRecruitmentPostCreated(RecruitmentPostCreated event) {
        service.createForRecruitmentPost(event);
    }
}
