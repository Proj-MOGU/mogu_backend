package com.mogu.payment.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("mogu.payment.toss")
public record TossPaymentsProperties(String baseUrl, String secretKey, Duration connectTimeout, Duration readTimeout) {
    @Override
    public String toString() {
        return "TossPaymentsProperties[baseUrl=" + baseUrl + ", secretKey=[REDACTED], connectTimeout=" + connectTimeout
                + ", readTimeout=" + readTimeout + "]";
    }
}
