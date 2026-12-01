package com.mogu.post.infrastructure;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataAccessException;

/** DB 행 내용이 전역 오류 로그에 전달되지 않도록 원인 예외를 보존하지 않는다. */
final class PostInsertException extends DataAccessException {
    private final String sqlState;
    private final String constraint;

    private PostInsertException(String sqlState, String constraint) {
        super("post insert failed: sqlState=" + sqlState + ", constraint=" + constraint);
        this.sqlState = sqlState;
        this.constraint = constraint;
    }

    static PostInsertException sanitized(RuntimeException failure) {
        String sqlState = "unknown";
        String constraint = "unknown";
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql
                    && sql.getSQLState() != null
                    && sql.getSQLState().matches("[A-Z0-9]{5}")) {
                sqlState = sql.getSQLState();
            }
            if (cause instanceof ConstraintViolationException violation
                    && violation.getConstraintName() != null
                    && violation.getConstraintName().matches("[A-Za-z_][A-Za-z0-9_]{0,62}")) {
                constraint = violation.getConstraintName();
            }
        }
        return new PostInsertException(sqlState, constraint);
    }

    String sqlState() {
        return sqlState;
    }

    String constraint() {
        return constraint;
    }
}
