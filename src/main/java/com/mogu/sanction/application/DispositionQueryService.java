package com.mogu.sanction.application;

import com.mogu.sanction.domain.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DispositionQueryService {
    private final DispositionHistoryRepository repository;

    public DispositionQueryService(DispositionHistoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<DispositionHistory> findHistory(UUID memberId) {
        return repository.findByMemberId(memberId);
    }
}
