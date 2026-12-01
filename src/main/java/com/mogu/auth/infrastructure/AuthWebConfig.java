package com.mogu.auth.infrastructure;

import com.mogu.auth.api.PendingRegistration;
import com.mogu.common.auth.CurrentMember;
import java.util.List;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class AuthWebConfig implements WebMvcConfigurer {
    static {
        SpringDocUtils.getConfig().addAnnotationsToIgnore(PendingRegistration.class);
    }

    @Bean
    CurrentMember currentMember() {
        return new SecurityContextCurrentMember();
    }

    @Bean
    AdminMappingValidator adminMappingValidator() {
        return new AdminMappingValidator();
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new LoginMemberArgumentResolver(currentMember()));
        resolvers.add(new PendingRegistrationArgumentResolver());
        resolvers.add(new LoginOperatorArgumentResolver());
    }
}
