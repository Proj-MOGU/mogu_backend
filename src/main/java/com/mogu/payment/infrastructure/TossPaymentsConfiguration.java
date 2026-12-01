package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.PaymentGateway;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TossPaymentsProperties.class)
public class TossPaymentsConfiguration {
    @Bean
    PaymentGateway paymentGateway(TossPaymentsProperties properties) {
        return new TossPaymentGateway(properties);
    }
}
