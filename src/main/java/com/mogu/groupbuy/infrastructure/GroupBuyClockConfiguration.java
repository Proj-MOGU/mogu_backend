package com.mogu.groupbuy.infrastructure;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class GroupBuyClockConfiguration {
    @Bean("groupBuyClock")
    Clock groupBuyClock() {
        return Clock.systemUTC();
    }
}
