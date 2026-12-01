package com.mogu.post.infrastructure;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.mogu.post.domain.RecruitmentPost;
import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

class RecruitmentPostRepositoryAdapterTest {
    @ParameterizedTest
    @CsvSource({
        "23514,ck_post_capacity,false",
        "23505,post_recruitment_pkey,false",
        "23514,ck_post_capacity,true",
        "23505,post_recruitment_pkey,true"
    })
    @DisplayName("저장 예외는 원인과 행 정보를 제거하고 SQLState와 제약 이름만 전달한다")
    void sanitizesDatabaseFailures(String state, String constraint, boolean springException) {
        // given
        var entityManager = mock(EntityManager.class);
        var adapter = new RecruitmentPostRepositoryAdapter(mock(JpaRecruitmentPostRepository.class), entityManager);
        var sql =
                new SQLException("Failing row contains (37.572345678912345, 127.032345678912345, 비공개 아파트 101호)", state);
        var persistence = new ConstraintViolationException("SQL and private row values", sql, constraint);
        RuntimeException failure =
                springException ? new DataIntegrityViolationException("private row", persistence) : persistence;
        // Cover both persist and flush failing before any event can be published.
        if (springException) doThrow(failure).when(entityManager).persist(any());
        else doThrow(failure).when(entityManager).flush();
        // when
        var sanitized = catchThrowableOfType(
                () -> adapter.save(RecruitmentPost.create(AUTHOR, draft(), NOW)), PostInsertException.class);
        // then
        assertThat(sanitized).hasMessage("post insert failed: sqlState=" + state + ", constraint=" + constraint);
        assertThat(sanitized.getCause()).isNull();
        assertThat(sanitized.getSuppressed()).isEmpty();
        var trace = new java.io.StringWriter();
        sanitized.printStackTrace(new java.io.PrintWriter(trace));
        assertThat(trace.toString())
                .doesNotContain(
                        "37.572345678912345",
                        "127.032345678912345",
                        "비공개 아파트 101호",
                        "Failing row contains",
                        "SQL and private row values",
                        "private row");
    }
}
