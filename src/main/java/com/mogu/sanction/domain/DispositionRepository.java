package com.mogu.sanction.domain;

import com.mogu.common.auth.MemberId;
import java.util.*;

public interface DispositionRepository {
    void save(Disposition disposition);

    Optional<Disposition> findById(UUID id);

    List<Disposition> findUnliftedByMemberId(MemberId memberId);
}
