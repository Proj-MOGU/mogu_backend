package com.mogu.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class StorageConfigTest {
    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(StorageConfig.class);

    @Test
    @DisplayName("저장소에 접속하지 않고 클라이언트와 서명 빈을 생성한다")
    void createsBeansWithoutConnectingToStorage() {
        // given
        ApplicationContextRunner runner = configuredRunner("http://127.0.0.1:1");

        // when
        runner.run(context -> {
            // then
            assertThat(context).hasNotFailed().hasSingleBean(S3Client.class).hasSingleBean(S3Presigner.class);
            assertThat(context.getBeanFactory().getBeanDefinition("s3Client").getDestroyMethodName())
                    .isEqualTo("close");
            assertThat(context.getBeanFactory().getBeanDefinition("s3Presigner").getDestroyMethodName())
                    .isEqualTo("close");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"endpoint", "region", "bucket", "access-key", "secret-key"})
    @DisplayName("필수 저장소 설정이 비어 있으면 시작에 실패한다")
    void failsWhenRequiredPropertyIsEmpty(String property) {
        // given
        ApplicationContextRunner runner =
                configuredRunner("http://127.0.0.1:1").withPropertyValues("mogu.storage." + property + "=");

        // when
        runner.run(context -> {
            // then
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"endpoint", "region", "bucket", "access-key", "secret-key"})
    @DisplayName("필수 저장소 설정이 누락되면 시작에 실패한다")
    void failsWhenRequiredPropertyIsMissing(String property) {
        // given
        String[] properties = {
            "mogu.storage.endpoint=http://127.0.0.1:1",
            "mogu.storage.region=us-east-1",
            "mogu.storage.bucket=mogu",
            "mogu.storage.access-key=test-access-key",
            "mogu.storage.secret-key=test-secret-key"
        };
        ApplicationContextRunner runner = contextRunner.withPropertyValues(Arrays.stream(properties)
                .filter(value -> !value.startsWith("mogu.storage." + property + "="))
                .toArray(String[]::new));

        // when
        runner.run(context -> {
            // then
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"access-key", "secret-key"})
    @DisplayName("환경 변수가 치환되지 않은 저장소 자격 증명으로는 시작할 수 없다")
    void failsWhenCredentialPlaceholderIsUnresolved(String property) {
        // given
        ApplicationContextRunner runner = configuredRunner("http://127.0.0.1:1")
                .withPropertyValues("mogu.storage." + property + "=${MOGU_STORAGE_MISSING_TEST_CREDENTIAL}");

        // when
        runner.run(context -> {
            // then
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    @DisplayName("저장소 설정 문자열은 접근 키와 비밀 키를 가린다")
    void masksCredentialsInToString() {
        // given
        StorageProperties properties = new StorageProperties(
                URI.create("http://localhost:9000"), "us-east-1", "mogu", "test-access-key", "test-secret-key");

        // when
        String description = properties.toString();

        // then
        assertThat(description)
                .contains("accessKey=***", "secretKey=***")
                .doesNotContain(properties.accessKey(), properties.secretKey());
    }

    private ApplicationContextRunner configuredRunner(String endpoint) {
        return contextRunner.withPropertyValues(
                "mogu.storage.endpoint=" + endpoint,
                "mogu.storage.region=us-east-1",
                "mogu.storage.bucket=mogu",
                "mogu.storage.access-key=test-access-key",
                "mogu.storage.secret-key=test-secret-key");
    }

    @Nested
    @Testcontainers(disabledWithoutDocker = true)
    @DisplayName("실제 RustFS 연결")
    class RustfsIntegration {
        @Container
        private final GenericContainer<?> rustfs = new GenericContainer<>("rustfs/rustfs:1.0.7")
                .withExposedPorts(9000)
                .withEnv("RUSTFS_ACCESS_KEY", "mogu-local")
                .withEnv("RUSTFS_SECRET_KEY", "mogu-local-secret")
                .withEnv("RUSTFS_VOLUMES", "/data")
                .waitingFor(Wait.forHttp("/health").forPort(9000).forStatusCode(200))
                .withStartupTimeout(Duration.ofSeconds(60));

        private ApplicationContextRunner rustfsRunner() {
            return configuredRunner("http://" + rustfs.getHost() + ":" + rustfs.getMappedPort(9000))
                    .withPropertyValues(
                            "mogu.storage.access-key=mogu-local", "mogu.storage.secret-key=mogu-local-secret");
        }

        @Test
        @DisplayName("서명된 PUT 주소로 업로드한 객체의 크기를 조회한다")
        void uploadsUsingPresignedPutUrl() {
            // given
            byte[] content = "storage integration test".getBytes(StandardCharsets.UTF_8);
            rustfsRunner().run(context -> {
                S3Client client = context.getBean(S3Client.class);
                S3Presigner presigner = context.getBean(S3Presigner.class);
                String bucket = context.getBean(StorageProperties.class).bucket();
                String key = "storage-config-test.txt";
                client.createBucket(request -> request.bucket(bucket));
                var presignedRequest =
                        presigner.presignPutObject(request -> request.signatureDuration(Duration.ofMinutes(1))
                                .putObjectRequest(PutObjectRequest.builder()
                                        .bucket(bucket)
                                        .key(key)
                                        .build()));

                // when
                HttpRequest.Builder upload = HttpRequest.newBuilder(
                                presignedRequest.url().toURI())
                        .timeout(Duration.ofSeconds(5))
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(content));
                presignedRequest.signedHeaders().forEach((name, values) -> {
                    if (!name.equalsIgnoreCase("host")) {
                        values.forEach(value -> upload.header(name, value));
                    }
                });
                try (HttpClient httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(2))
                        .build()) {
                    HttpResponse<Void> response =
                            httpClient.send(upload.build(), HttpResponse.BodyHandlers.discarding());

                    // then
                    assertThat(response.statusCode()).isEqualTo(200);
                    assertThat(client.headObject(
                                            request -> request.bucket(bucket).key(key))
                                    .contentLength())
                            .isEqualTo((long) content.length);
                }
            });
        }

        @Test
        @DisplayName("서명한 콘텐츠 형식과 길이가 같은 PUT 요청은 업로드에 성공한다")
        void uploadsWhenSignedContentTypeAndLengthMatch() {
            // given
            byte[] content = "signed upload test".getBytes(StandardCharsets.UTF_8);
            rustfsRunner().run(context -> {
                S3Client client = context.getBean(S3Client.class);
                S3Presigner presigner = context.getBean(S3Presigner.class);
                String bucket = context.getBean(StorageProperties.class).bucket();
                String key = "signed-content.png";
                client.createBucket(request -> request.bucket(bucket));
                var presignedRequest =
                        presigner.presignPutObject(request -> request.signatureDuration(Duration.ofMinutes(1))
                                .putObjectRequest(PutObjectRequest.builder()
                                        .bucket(bucket)
                                        .key(key)
                                        .contentType("image/png")
                                        .contentLength((long) content.length)
                                        .build()));
                assertThat(presignedRequest.signedHeaders()).containsKeys("content-type", "content-length");
                HttpRequest upload = HttpRequest.newBuilder(
                                presignedRequest.url().toURI())
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "image/png")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                        .build();

                // when
                // Content-Length는 BodyPublisher가 실제 바이트 수로 설정한다.
                try (HttpClient httpClient = HttpClient.newHttpClient()) {
                    HttpResponse<Void> response = httpClient.send(upload, HttpResponse.BodyHandlers.discarding());

                    // then
                    assertThat(response.statusCode()).isEqualTo(200);
                    var storedObject =
                            client.headObject(request -> request.bucket(bucket).key(key));
                    assertThat(storedObject.contentLength()).isEqualTo((long) content.length);
                    assertThat(storedObject.contentType()).isEqualTo("image/png");
                }
            });
        }

        @Test
        @DisplayName("서명한 콘텐츠 형식과 다른 PUT 요청은 거부한다")
        void rejectsUploadWhenSignedContentTypeDiffers() {
            // given
            byte[] content = "signed upload test".getBytes(StandardCharsets.UTF_8);
            rustfsRunner().run(context -> {
                S3Client client = context.getBean(S3Client.class);
                S3Presigner presigner = context.getBean(S3Presigner.class);
                String bucket = context.getBean(StorageProperties.class).bucket();
                client.createBucket(request -> request.bucket(bucket));
                var presignedRequest =
                        presigner.presignPutObject(request -> request.signatureDuration(Duration.ofMinutes(1))
                                .putObjectRequest(PutObjectRequest.builder()
                                        .bucket(bucket)
                                        .key("mismatched-content.png")
                                        .contentType("image/png")
                                        .contentLength((long) content.length)
                                        .build()));
                assertThat(presignedRequest.signedHeaders()).containsKeys("content-type", "content-length");
                HttpRequest upload = HttpRequest.newBuilder(
                                presignedRequest.url().toURI())
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "image/jpeg")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                        .build();

                // when
                try (HttpClient httpClient = HttpClient.newHttpClient()) {
                    HttpResponse<Void> response = httpClient.send(upload, HttpResponse.BodyHandlers.discarding());

                    // then
                    assertThat(response.statusCode()).isEqualTo(403);
                }
            });
        }
    }
}
