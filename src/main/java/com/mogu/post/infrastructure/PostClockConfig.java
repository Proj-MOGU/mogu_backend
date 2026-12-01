package com.mogu.post.infrastructure;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PostClockConfig {
    @Bean(defaultCandidate = false)
    Clock postClock() {
        return Clock.systemUTC();
    }
}
