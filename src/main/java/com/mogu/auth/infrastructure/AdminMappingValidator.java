package com.mogu.auth.infrastructure;

import com.mogu.common.auth.LoginMember;
import com.mogu.common.auth.LoginOperator;
import java.util.Arrays;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** DB 없이 모든 MVC 핸들러의 운영 경계를 기동 시 검사한다. */
public class AdminMappingValidator implements ApplicationListener<ContextRefreshedEvent> {
    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        event.getApplicationContext()
                .getBeansOfType(RequestMappingHandlerMapping.class)
                .values()
                .forEach(mapping -> mapping.getHandlerMethods().forEach((info, method) -> {
                    boolean operator = Arrays.stream(method.getMethodParameters())
                            .anyMatch(p -> p.hasParameterAnnotation(LoginOperator.class));
                    boolean member = Arrays.stream(method.getMethodParameters())
                            .anyMatch(p -> p.hasParameterAnnotation(LoginMember.class));
                    for (String path : info.getPatternValues()) {
                        boolean admin = path.startsWith("/api/admin/");
                        if ((operator && !admin) || (admin && member))
                            throw new IllegalStateException("Invalid admin mapping: " + method + " path=" + path);
                    }
                }));
    }
}
