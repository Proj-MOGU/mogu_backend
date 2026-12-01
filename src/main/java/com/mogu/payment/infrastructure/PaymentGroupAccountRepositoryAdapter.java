package com.mogu.payment.infrastructure;

import com.mogu.common.groupbuy.GroupId;
import com.mogu.payment.domain.PaymentGroupAccountRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentGroupAccountRepositoryAdapter implements PaymentGroupAccountRepository {
    private final EntityManager entityManager;

    public PaymentGroupAccountRepositoryAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void lock(GroupId groupId) {
        entityManager
                .createNativeQuery(
                        "INSERT INTO pay_group_account (group_id, created_at) VALUES (:id, CURRENT_TIMESTAMP) ON"
                                + " CONFLICT DO NOTHING")
                .setParameter("id", groupId.value())
                .executeUpdate();
        entityManager
                .createNativeQuery("SELECT group_id FROM pay_group_account WHERE group_id = :id FOR UPDATE")
                .setParameter("id", groupId.value())
                .getSingleResult();
    }
}
