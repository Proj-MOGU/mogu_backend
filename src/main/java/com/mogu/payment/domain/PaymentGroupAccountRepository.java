package com.mogu.payment.domain;

import com.mogu.common.groupbuy.GroupId;

public interface PaymentGroupAccountRepository {
    /** Must be called within the caller's transaction. */
    void lock(GroupId groupId);
}
