package com.mogu.sanction.domain;

import com.mogu.common.error.BusinessException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class SanctionRules {
    private SanctionRules() {}

    public static void duration(DispositionType type, Integer days) {
        if (type == null
                || (type == DispositionType.SUSPENSION
                        ? days == null || !Set.of(1, 3, 7, 30).contains(days)
                        : days != null)) throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_DURATION);
    }

    public static void reason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_REASON);
    }

    public static void reports(Collection<UUID> ids) {
        if (ids == null
                || ids.isEmpty()
                || ids.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(ids).size() != ids.size())
            throw new BusinessException(SanctionErrorCode.SANCTION_INVALID_REPORT_IDS);
    }

    public static void reauthentication(String provider, String token) {
        if (provider == null || provider.isBlank() || token == null || token.isBlank())
            throw new BusinessException(SanctionErrorCode.SANCTION_REAUTHENTICATION_REQUIRED);
    }
}
