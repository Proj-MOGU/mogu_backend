package com.mogu.sanction.domain;

import com.mogu.common.auth.MemberId;
import java.time.Instant;
import java.util.*;

public interface MemberSanctionStateRepository {
    MemberSanctionState lock(MemberId memberId, Instant now);

    void save(MemberSanctionState state);
}
