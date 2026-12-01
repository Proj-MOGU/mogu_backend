package com.mogu.common.storage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("mogu.storage")
public record StorageProperties(
        @NotNull URI endpoint,
        @NotBlank String region,
        @NotBlank String bucket,
        @NotBlank String accessKey,
        @NotBlank String secretKey) {

    public StorageProperties {
        if ((accessKey != null && accessKey.startsWith("${")) || (secretKey != null && secretKey.startsWith("${"))) {
            throw new IllegalArgumentException("저장소 접근 키와 비밀 키의 환경 변수를 설정해야 합니다.");
        }
    }

    @Override
    public String toString() {
        return "StorageProperties[endpoint=" + endpoint + ", region=" + region + ", bucket=" + bucket
                + ", accessKey=***, secretKey=***]";
    }
}
