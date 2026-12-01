package com.mogu.post.infrastructure;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class PostClockConfigTest {
    @Test
    @DisplayName("게시글 시계는 기존 도메인의 기본 Clock 주입에 영향을 주지 않는다")
    void keepsPostClockSeparateFromDefaultClock() {
        // given
        var runner =
                new ApplicationContextRunner().withUserConfiguration(PostClockConfig.class, ExistingClockConfig.class);
        // when / then
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            var clocks = context.getBean(SelectedClocks.class);
            assertThat(clocks.existing()).isSameAs(CLOCK);
            assertThat(clocks.post()).isSameAs(context.getBean("postClock"));
            assertThat(clocks.post()).isNotSameAs(CLOCK);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class ExistingClockConfig {
        @Bean
        Clock existingClock() {
            return CLOCK;
        }

        @Bean
        SelectedClocks selectedClocks(Clock existing, @Qualifier("postClock") Clock post) {
            return new SelectedClocks(existing, post);
        }
    }

    record SelectedClocks(Clock existing, Clock post) {}
}
