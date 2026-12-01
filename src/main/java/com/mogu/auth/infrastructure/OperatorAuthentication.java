package com.mogu.auth.infrastructure;

import com.mogu.common.auth.OperatorId;
import java.util.List;
import java.util.Objects;
import org.springframework.security.authentication.AbstractAuthenticationToken;

public class OperatorAuthentication extends AbstractAuthenticationToken {
    private final OperatorId operatorId;

    public OperatorAuthentication(OperatorId operatorId) {
        super(List.of());
        this.operatorId = Objects.requireNonNull(operatorId);
        super.setAuthenticated(true);
    }

    @Override
    public OperatorId getPrincipal() {
        return operatorId;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
