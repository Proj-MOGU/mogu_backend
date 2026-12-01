package com.mogu.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.member.infrastructure.MemberClockConfig;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MemberProfilePropertiesTest {
    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(MemberClockConfig.class);

    @Test
    @DisplayName("프로필 사진 설정을 생략하면 코드 기본값을 적용한다")
    void bindsDefaults() {
        // given / when
        runner.run(context -> {
            // then
            assertThat(context).hasNotFailed();
            var p = context.getBean(MemberProperties.class).profileImage();
            assertThat(p.maxSize().toBytes()).isEqualTo(5L * 1024 * 1024);
            assertThat(p.uploadUrlTtl()).isEqualTo(Duration.ofMinutes(10));
            assertThat(p.viewUrlTtl()).isEqualTo(Duration.ofMinutes(10));
            assertThat(p.unconfirmedRetention()).isEqualTo(Duration.ofHours(1));
            assertThat(p.cleanupInterval()).isEqualTo(Duration.ofMinutes(1));
            assertThat(p.cleanupBatchSize()).isEqualTo(50);
            assertThat(p.cleanupEnabled()).isTrue();
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "max-size=0B",
                "max-size=-1B",
                "upload-url-ttl=0s",
                "upload-url-ttl=-1s",
                "view-url-ttl=0s",
                "view-url-ttl=-1s",
                "unconfirmed-retention=0s",
                "unconfirmed-retention=-1s",
                "cleanup-interval=0s",
                "cleanup-interval=-1s",
                "cleanup-batch-size=0",
                "cleanup-batch-size=-1",
                "upload-url-ttl=1h",
                "upload-url-ttl=2h"
            })
    @DisplayName("양수가 아닌 설정과 보존 기간 이상인 업로드 유효 시간으로 시작할 수 없다")
    void rejectsInvalidConfiguration(String setting) {
        // given / when / then
        runner.withPropertyValues("mogu.member.profile-image." + setting)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("명시한 사진 설정을 바인딩하고 정리 비활성화를 허용한다")
    void bindsExplicitConfiguration() {
        // given / when
        runner.withPropertyValues(
                        "mogu.member.profile-image.max-size=2MB",
                        "mogu.member.profile-image.upload-url-ttl=1m",
                        "mogu.member.profile-image.view-url-ttl=2m",
                        "mogu.member.profile-image.unconfirmed-retention=3m",
                        "mogu.member.profile-image.cleanup-interval=2s",
                        "mogu.member.profile-image.cleanup-batch-size=3",
                        "mogu.member.profile-image.cleanup-enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    var p = context.getBean(MemberProperties.class).profileImage();
                    assertThat(p.maxSize().toBytes()).isEqualTo(2L * 1024 * 1024);
                    assertThat(p.uploadUrlTtl()).isEqualTo(Duration.ofMinutes(1));
                    assertThat(p.viewUrlTtl()).isEqualTo(Duration.ofMinutes(2));
                    assertThat(p.unconfirmedRetention()).isEqualTo(Duration.ofMinutes(3));
                    assertThat(p.cleanupInterval()).isEqualTo(Duration.ofSeconds(2));
                    assertThat(p.cleanupBatchSize()).isEqualTo(3);
                    assertThat(p.cleanupEnabled()).isFalse();
                });
    }
}
