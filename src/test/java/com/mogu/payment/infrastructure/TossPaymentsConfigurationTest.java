package com.mogu.payment.infrastructure;

import static org.assertj.core.api.Assertions.*;

import com.mogu.payment.domain.PaymentGateway;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TossPaymentsConfigurationTest {
    @Test
    @DisplayName("토스 비밀 키 없이 설정을 바인딩하고 게이트웨이 빈을 생성한다")
    void startsWithoutSecretKey() {
        // given
        var contextRunner = new ApplicationContextRunner()
                .withUserConfiguration(TossPaymentsConfiguration.class)
                .withPropertyValues(
                        "mogu.payment.toss.base-url=http://127.0.0.1:1",
                        "mogu.payment.toss.secret-key=",
                        "mogu.payment.toss.connect-timeout=5s",
                        "mogu.payment.toss.read-timeout=30s");
        // when
        contextRunner.run(context -> {
            // then
            assertThat(context).hasNotFailed().hasSingleBean(PaymentGateway.class);
            var properties = context.getBean(TossPaymentsProperties.class);
            assertThat(properties.secretKey()).isEmpty();
            assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(30));
        });
    }
}
