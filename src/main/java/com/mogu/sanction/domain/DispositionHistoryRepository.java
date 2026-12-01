package com.mogu.sanction.domain;

import java.util.*;

public interface DispositionHistoryRepository {
    List<DispositionHistory> findByMemberId(UUID memberId);
}
