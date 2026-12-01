package com.mogu.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.mogu.common.auth.MemberId;
import com.mogu.common.auth.WithLoginMember;
import com.mogu.common.error.BusinessException;
import com.mogu.common.storage.StorageProperties;
import com.mogu.member.domain.MemberErrorCode;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import com.mogu.member.infrastructure.S3ProfileImageStorage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@SpringBootTest(properties = "mogu.member.profile-image.cleanup-enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@MockitoSpyBean(types = ProfileImageStorage.class)
@WithLoginMember(ProfileImageIntegrationTest.MEMBER_ID)
class ProfileImageIntegrationTest {
    static final String MEMBER_ID = "b74393cb-270c-46de-b148-c0988b239062";
    private static final String BUCKET = "mogu-profile-image-test";
    private static final String IMAGE_PATH = "/api/members/me/profile-image";
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3, 4};

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    @Container
    static final GenericContainer<?> rustfs = new GenericContainer<>("rustfs/rustfs:1.0.7")
            .withExposedPorts(9000)
            .withEnv("RUSTFS_ACCESS_KEY", "mogu-local")
            .withEnv("RUSTFS_SECRET_KEY", "mogu-local-secret")
            .withEnv("RUSTFS_VOLUMES", "/data")
            .waitingFor(Wait.forHttp("/health").forPort(9000).forStatusCode(200))
            .withStartupTimeout(Duration.ofSeconds(60));

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("mogu.storage.endpoint", () -> "http://" + rustfs.getHost() + ":" + rustfs.getMappedPort(9000));
        registry.add("mogu.storage.region", () -> "us-east-1");
        registry.add("mogu.storage.bucket", () -> BUCKET);
        registry.add("mogu.storage.access-key", () -> "mogu-local");
        registry.add("mogu.storage.secret-key", () -> "mogu-local-secret");
    }

    private final MockMvc mvc;
    private final MemberProfileService profiles;
    private final ProfileImageService images;
    private final ProfileImageCleanupService cleanup;
    private final ProfileImageStorage storage;
    private final S3Client s3;
    private final JdbcClient jdbc;
    private final S3Presigner presigner;

    @Autowired
    ProfileImageIntegrationTest(
            MockMvc mvc,
            MemberProfileService profiles,
            ProfileImageService images,
            ProfileImageCleanupService cleanup,
            ProfileImageStorage storage,
            S3Client s3,
            JdbcClient jdbc,
            S3Presigner presigner) {
        this.mvc = mvc;
        this.profiles = profiles;
        this.images = images;
        this.cleanup = cleanup;
        this.storage = storage;
        this.s3 = s3;
        this.jdbc = jdbc;
        this.presigner = presigner;
    }

    @BeforeEach
    void prepareBucketAndProfile() {
        if (s3.listBuckets().buckets().stream().noneMatch(bucket -> BUCKET.equals(bucket.name()))) {
            s3.createBucket(request -> request.bucket(BUCKET));
        }
        jdbc.sql("DELETE FROM member_profile_image_cleanup").update();
        jdbc.sql("DELETE FROM member_profile WHERE member_id = :id")
                .param("id", UUID.fromString(MEMBER_ID))
                .update();
        profiles.createIncompleteProfile(new CreateMemberProfileCommand(MemberId.from(MEMBER_ID), Instant.now()));
    }

    @Test
    @DisplayName("미완성 프로필도 실제 서명 PUT 업로드와 확정 뒤 내 프로필 주소로 사진을 조회한다")
    void uploadsConfirmsAndViewsImage() throws Exception {
        // given
        Upload upload = upload(PNG);
        assertThat(cleanupCount(upload.objectKey())).isEqualTo(1);

        // when
        confirm(upload.objectKey())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.profileImageUrl").isString());
        URI viewUrl = myImageUrl();

        // then
        HttpResponse<byte[]> viewed = download(viewUrl);
        assertThat(viewed.statusCode()).isEqualTo(200);
        assertThat(viewed.body()).containsExactly(PNG);
        assertUploadDeletionDelayed(upload.objectKey());
        assertThat(storedKey()).startsWith("member/profile/" + MEMBER_ID + "/").isNotEqualTo(upload.objectKey());
        assertThat(cleanupCount(storedKey())).isZero();
        confirm(upload.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
    }

    @Test
    @DisplayName("사진 주소는 공개 프로필에도 포함되며 비공개 항목은 노출하지 않는다")
    void exposesImageInPublicProfile() throws Exception {
        // given
        profiles.updateMyProfile(new UpdateMyProfileCommand(MemberId.from(MEMBER_ID), nickname(), "소개"));
        Upload upload = upload(PNG);
        confirm(upload.objectKey()).andExpect(status().isOk());

        // when
        String response = mvc.perform(get("/api/members/{id}", MEMBER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").isString())
                .andExpect(jsonPath("$.registeredAt").doesNotExist())
                .andExpect(jsonPath("$.completed").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // then
        URI viewUrl = URI.create(JsonPath.read(response, "$.profileImageUrl"));
        HttpResponse<byte[]> viewed = download(viewUrl);
        assertThat(viewed.statusCode()).isEqualTo(200);
        assertThat(viewed.body()).containsExactly(PNG);
    }

    @Test
    @DisplayName("임의 URL과 다른 회원에게 발급하여 실제 업로드한 키는 확정할 수 없다")
    void rejectsUrlAndAnotherMembersUploadedKey() throws Exception {
        // given
        MemberId other = new MemberId(UUID.randomUUID());
        profiles.createIncompleteProfile(new CreateMemberProfileCommand(other, Instant.now()));
        ProfileImageUploadResult otherUpload = images.issueUploadUrl(other, "image/png", PNG.length);
        putObject(new Upload(otherUpload.objectKey(), otherUpload.uploadUrl(), otherUpload.uploadHeaders()), PNG);

        // when / then
        for (String key : new String[] {"https://example.com/a.png", otherUpload.objectKey()}) {
            confirm(key)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        }
        assertThat(storedKey()).isNull();
        assertThat(cleanupCount(otherUpload.objectKey())).isEqualTo(1);
    }

    @Test
    @DisplayName("PNG 헤더의 텍스트 복사본은 거부하며 독립 트랜잭션의 정리 행을 보존하고 만료 뒤 삭제한다")
    void rejectsTextBytesWithPngContentType() throws Exception {
        // given
        byte[] text = "this is not a PNG image".getBytes(StandardCharsets.UTF_8);
        Upload upload = upload(text);

        // when
        confirm(upload.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));

        // then
        assertThat(storedKey()).isNull();
        assertThat(cleanupCount(upload.objectKey())).isEqualTo(1);
        assertThat(pendingProfileKeys()).hasSize(1);
        String clone = pendingProfileKeys().getFirst();
        assertRetainedClone(clone);
        assertThat(objectBytes(clone)).containsExactly(text);
        cleanup.cleanup(clone);
        assertThat(cleanupCount(clone)).isEqualTo(1);
        forceDue(clone);
        cleanup.cleanup(clone);
        assertThat(objectExists(clone)).isFalse();
        assertThat(cleanupCount(clone)).isZero();
        assertThat(objectExists(upload.objectKey())).isTrue();
    }

    @Test
    @DisplayName("업로드 원본이 없으면 400이며 정리 행은 남지만 프로필 복사 객체는 없다")
    void rejectsMissingObjectWithoutCreatingCopy() throws Exception {
        // given
        Upload missing = issue(PNG.length);

        // when / then
        confirm(missing.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        assertThat(storedKey()).isNull();
        assertThat(cleanupCount(missing.objectKey())).isEqualTo(1);
        assertThat(pendingProfileKeys()).hasSize(1);
        String clone = pendingProfileKeys().getFirst();
        assertRetainedClone(clone);
        assertThat(objectExists(clone)).isFalse();
    }

    @Test
    @DisplayName("업로드 만료 뒤 정리 실패로 삭제를 연기해도 확정 기한이 지나면 400이다")
    void rejectsExpiredUploadAfterFailedCleanupAndPostponement() throws Exception {
        // given
        Upload expired = upload(PNG);
        Instant past = Instant.now().minusSeconds(60);
        jdbc.sql("""
            UPDATE member_profile_image_cleanup
            SET confirm_until = :past, delete_after = :past WHERE object_key = :key
            """)
                .param("past", Timestamp.from(past))
                .param("key", expired.objectKey())
                .update();
        doThrow(new ProfileImageStorageException()).when(storage).delete(expired.objectKey());
        try {
            assertThatThrownBy(() -> cleanup.cleanup(expired.objectKey()))
                    .isInstanceOf(ProfileImageStorageException.class);
        } finally {
            reset(storage);
        }
        Instant postponed = Instant.now().plusSeconds(3600);
        cleanup.postpone(expired.objectKey(), postponed);

        // when / then
        confirm(expired.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        assertThat(storedKey()).isNull();
        assertThat(cleanupPurpose(expired.objectKey())).isEqualTo("UPLOAD");
        assertThat(deleteAfter(expired.objectKey())).isAfter(Instant.now());
        assertThat(jdbc.sql("SELECT confirm_until FROM member_profile_image_cleanup WHERE object_key = :key")
                        .param("key", expired.objectKey())
                        .query((rs, row) -> rs.getTimestamp(1).toInstant())
                        .single())
                .isBefore(Instant.now());
    }

    @Test
    @DisplayName("확정 뒤 같은 길이의 PNG 헤더 텍스트를 같은 업로드 URL로 올려도 프로필 복사본은 바뀌지 않는다")
    void replayingUploadUrlCannotChangeConfirmedProfile() throws Exception {
        // given
        Upload upload = upload(PNG);
        confirm(upload.objectKey()).andExpect(status().isOk());
        String profileKey = storedKey();
        URI originalView = myImageUrl();
        byte[] text = "not-png-data".getBytes(StandardCharsets.UTF_8);
        assertThat(text).hasSameSizeAs(PNG);

        // when
        putObject(upload, text);

        // then
        assertThat(objectBytes(upload.objectKey())).containsExactly(text);
        assertThat(download(originalView).body()).containsExactly(PNG);
        HttpResponse<byte[]> viewed = download(myImageUrl());
        assertThat(viewed.statusCode()).isEqualTo(200);
        assertThat(viewed.body()).containsExactly(PNG);
        assertThat(storedKey()).isEqualTo(profileKey).isNotEqualTo(upload.objectKey());
        assertUploadDeletionDelayed(upload.objectKey());
    }

    @Test
    @DisplayName("실제 저장된 프로필 키는 업로드 확정 입력으로 사용할 수 없다")
    void rejectsProfileKeyAsConfirmationInput() throws Exception {
        // given
        Upload upload = upload(PNG);
        confirm(upload.objectKey()).andExpect(status().isOk());
        String profileKey = storedKey();

        // when / then
        confirm(profileKey)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        assertThat(storedKey()).isEqualTo(profileKey);
        assertThat(download(myImageUrl()).body()).containsExactly(PNG);
    }

    @Test
    @DisplayName("같은 키를 두 스레드가 동시에 확정하면 정확히 한 번만 성공한다")
    void confirmsSameKeyOnlyOnceConcurrently() throws Exception {
        // given
        Upload upload = upload(PNG);
        CountDownLatch copied = new CountDownLatch(2);
        doAnswer(invocation -> {
                    boolean result = (boolean) invocation.callRealMethod();
                    copied.countDown();
                    assertThat(copied.await(10, TimeUnit.SECONDS)).isTrue();
                    return result;
                })
                .when(storage)
                .copy(eq(ProfileImageUploadKey.parse(upload.objectKey())), any(ProfileImageKey.class));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        // when
        boolean first;
        boolean second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> attempt = () -> {
                ready.countDown();
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                try {
                    images.confirm(MemberId.from(MEMBER_ID), upload.objectKey());
                    return true;
                } catch (BusinessException exception) {
                    if (exception.errorCode() != MemberErrorCode.INVALID_PROFILE_IMAGE) throw exception;
                    return false;
                }
            };
            var firstAttempt = executor.submit(attempt);
            var secondAttempt = executor.submit(attempt);
            try {
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            first = firstAttempt.get(20, TimeUnit.SECONDS);
            second = secondAttempt.get(20, TimeUnit.SECONDS);
        } finally {
            reset(storage);
        }

        // then
        assertThat(new Boolean[] {first, second}).containsExactlyInAnyOrder(true, false);
        assertUploadDeletionDelayed(upload.objectKey());
        assertThat(storedKey()).startsWith("member/profile/" + MEMBER_ID + "/").isNotEqualTo(upload.objectKey());
        assertThat(cleanupCount(storedKey())).isZero();
        assertThat(pendingProfileKeys()).hasSize(1);
        String failedCopy = pendingProfileKeys().getFirst();
        assertThat(failedCopy).isNotEqualTo(storedKey());
        assertRetainedClone(failedCopy);
        assertThat(objectBytes(failedCopy)).containsExactly(PNG);
        assertThat(objectBytes(storedKey())).containsExactly(PNG);
    }

    @Test
    @DisplayName("사진 교체는 이전 프로필을 즉시 정리하고 업로드는 지연 정리하며 이전 업로드 재확정은 거부한다")
    void cleansUpReplacedImage() throws Exception {
        // given
        Upload previous = upload(PNG);
        confirm(previous.objectKey()).andExpect(status().isOk());
        String previousKey = storedKey();
        URI previousUrl = myImageUrl();
        Upload replacement = upload(PNG);

        // when
        confirm(replacement.objectKey()).andExpect(status().isOk());
        String replacementKey = storedKey();
        assertThat(cleanupPurpose(previousKey)).isEqualTo("DELETE");
        assertThat(deleteAfter(previousKey)).isBeforeOrEqualTo(Instant.now());
        cleanup.cleanup(previousKey);
        cleanup.cleanup(previous.objectKey());

        // then
        assertThat(download(previousUrl).statusCode()).isEqualTo(404);
        assertThat(download(myImageUrl()).body()).containsExactly(PNG);
        assertThat(replacementKey).isNotEqualTo(previousKey).isNotEqualTo(replacement.objectKey());
        assertThat(cleanupCount(previousKey)).isZero();
        assertUploadDeletionDelayed(previous.objectKey());
        assertUploadDeletionDelayed(replacement.objectKey());
        confirm(previous.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        assertThat(storedKey()).isEqualTo(replacementKey);
        forceDue(previous.objectKey());
        cleanup.cleanup(previous.objectKey());
        assertThat(objectExists(previous.objectKey())).isFalse();
        assertThat(cleanupCount(previous.objectKey())).isZero();
    }

    @Test
    @DisplayName("사진 삭제는 프로필 객체를 즉시 정리하고 업로드 정리는 지연하며 조회 주소를 생략한다")
    void removesImageAndCleansUpObject() throws Exception {
        // given
        profiles.updateMyProfile(new UpdateMyProfileCommand(MemberId.from(MEMBER_ID), nickname(), null));
        Upload upload = upload(PNG);
        confirm(upload.objectKey()).andExpect(status().isOk());
        String profileKey = storedKey();
        URI previousUrl = myImageUrl();

        // when
        mvc.perform(delete(IMAGE_PATH))
                .andExpect(status().isNoContent())
                .andExpect(result ->
                        assertThat(result.getResponse().getContentAsString()).isEmpty());
        assertThat(cleanupPurpose(profileKey)).isEqualTo("DELETE");
        assertThat(deleteAfter(profileKey)).isBeforeOrEqualTo(Instant.now());
        cleanup.cleanup(profileKey);
        cleanup.cleanup(upload.objectKey());

        // then
        assertThat(download(previousUrl).statusCode()).isEqualTo(404);
        assertThat(cleanupCount(profileKey)).isZero();
        assertUploadDeletionDelayed(upload.objectKey());
        assertThat(storedKey()).isNull();
        confirm(upload.objectKey())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        mvc.perform(get("/api/members/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").doesNotExist());
        mvc.perform(get("/api/members/{id}", MEMBER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").doesNotExist());
        mvc.perform(delete(IMAGE_PATH)).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("저장소 확인 장애는 503이며 기존 사진을 유지하고 닉네임 수정은 성공한다")
    void isolatesStorageFailureFromNicknameUpdates() throws Exception {
        // given
        Upload previous = upload(PNG);
        confirm(previous.objectKey()).andExpect(status().isOk());
        String previousKey = storedKey();
        Upload replacement = upload(PNG);
        URI unavailableEndpoint = URI.create("http://127.0.0.1:1");
        try (S3Client unavailableClient = S3Client.builder()
                .httpClientBuilder(Apache5HttpClient.builder().connectionTimeout(Duration.ofSeconds(2)))
                .endpointOverride(unavailableEndpoint)
                .region(Region.US_EAST_1)
                .forcePathStyle(true)
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create("test-access", "test-secret")))
                .overrideConfiguration(configuration -> configuration
                        .apiCallTimeout(Duration.ofSeconds(3))
                        .apiCallAttemptTimeout(Duration.ofSeconds(1)))
                .build()) {
            ProfileImageStorage unavailableStorage = new S3ProfileImageStorage(
                    unavailableClient,
                    presigner,
                    new StorageProperties(unavailableEndpoint, "us-east-1", BUCKET, "test-access", "test-secret"));
            // 복사는 RustFS에서 수행하고 복사본 검사만 실제 연결 불가 어댑터로 보낸다.
            doAnswer(invocation -> unavailableStorage.inspect(invocation.getArgument(0), invocation.getArgument(1)))
                    .when(storage)
                    .inspect(any(ProfileImageKey.class), anyInt());
            // when / then
            confirm(replacement.objectKey())
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("MEMBER_PROFILE_IMAGE_STORAGE_UNAVAILABLE"));
            mvc.perform(put("/api/members/me")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nickname\":\"" + nickname() + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.profileImageUrl").isString());
            assertThat(storedKey()).isEqualTo(previousKey);
            assertThat(cleanupCount(replacement.objectKey())).isEqualTo(1);
        } finally {
            reset(storage);
        }
    }

    @Test
    @DisplayName("자기 접두어의 유효한 사진이어도 서버가 발급하지 않은 객체 키는 확정할 수 없다")
    void rejectsUnissuedKeyEvenWithValidObject() throws Exception {
        // given
        ProfileImageUploadKey unissued = ProfileImageUploadKey.issue(MemberId.from(MEMBER_ID), ProfileImageType.PNG);
        s3.putObject(
                request -> request.bucket(BUCKET).key(unissued.value()).contentType("image/png"),
                RequestBody.fromBytes(PNG));

        // when / then
        confirm(unissued.value())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_PROFILE_IMAGE"));
        assertThat(storedKey()).isNull();
        assertThat(cleanupCount(unissued.value())).isZero();
    }

    @Test
    @DisplayName("사진 삭제 뒤 유효한 업로드 URL로 다시 올려도 만료 전에는 객체와 정리 대기 행을 보존한다")
    void preservesRemovedImageBeforeUploadUrlExpires() throws Exception {
        // given
        Upload upload = upload(PNG);

        confirm(upload.objectKey()).andExpect(status().isOk());
        mvc.perform(delete(IMAGE_PATH)).andExpect(status().isNoContent());

        // when
        cleanup.cleanup(upload.objectKey());
        assertThat(cleanupCount(upload.objectKey())).isEqualTo(1);
        putObject(upload, PNG);
        cleanup.cleanup(upload.objectKey());

        // then
        assertThat(objectBytes(upload.objectKey())).containsExactly(PNG);
        assertUploadDeletionDelayed(upload.objectKey());
        assertThat(storedKey()).isNull();
    }

    @Test
    @DisplayName("확정하지 않은 업로드는 만료 뒤 정리하면 객체와 대기 행이 함께 삭제된다")
    void cleansUpExpiredUnconfirmedUpload() throws Exception {
        // given
        Upload upload = upload(PNG);
        jdbc.sql("""
            UPDATE member_profile_image_cleanup
            SET confirm_until = :past, delete_after = :past WHERE object_key = :key
            """)
                .param("past", Timestamp.from(Instant.now().minusSeconds(60)))
                .param("key", upload.objectKey())
                .update();

        // when
        cleanup.cleanup(upload.objectKey());

        // then
        assertThat(objectExists(upload.objectKey())).isFalse();
        assertThat(cleanupCount(upload.objectKey())).isZero();
        assertThat(storedKey()).isNull();
    }

    private Upload issue(int size) throws Exception {
        String response = mvc.perform(post(IMAGE_PATH + "/upload-url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\",\"contentLength\":" + size + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadMethod").value("PUT"))
                .andExpect(jsonPath("$.expiresAt").isString())
                .andReturn()
                .getResponse()
                .getContentAsString();
        DocumentContext json = JsonPath.parse(response);
        Map<String, String> headers = json.read("$.uploadHeaders");
        assertThat(headers)
                .containsEntry("Content-Type", "image/png")
                .containsEntry("Content-Length", Integer.toString(size))
                .hasSize(2);
        Instant expiresAt = Instant.parse(json.read("$.expiresAt", String.class));
        assertThat(expiresAt).isAfter(Instant.now()).isBefore(Instant.now().plus(Duration.ofMinutes(11)));
        String objectKey = json.read("$.objectKey", String.class);
        assertThat(objectKey).startsWith("member/upload/" + MEMBER_ID + "/");
        assertThat(ProfileImageUploadKey.parse(objectKey).ownedBy(MemberId.from(MEMBER_ID)))
                .isTrue();
        return new Upload(objectKey, URI.create(json.read("$.uploadUrl", String.class)), headers);
    }

    private Upload upload(byte[] content) throws Exception {
        Upload upload = issue(content.length);
        putObject(upload, content);
        return upload;
    }

    private void putObject(Upload upload, byte[] content) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(upload.url())
                .timeout(Duration.ofSeconds(10))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content));
        upload.headers().forEach((name, value) -> {
            // HttpClient는 Content-Length를 제한한다. 길이가 같은 BodyPublisher가 그 값을 전송한다.
            if (name.equalsIgnoreCase("Content-Length")) {
                assertThat(value).isEqualTo(Integer.toString(content.length));
            } else {
                request.header(name, value);
            }
        });
        try (HttpClient http =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            int result = http.send(request.build(), HttpResponse.BodyHandlers.discarding())
                    .statusCode();
            assertThat(result).isEqualTo(200);
        }
    }

    private ResultActions confirm(String objectKey) throws Exception {
        return mvc.perform(put(IMAGE_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKey\":\"" + objectKey + "\"}"));
    }

    private URI myImageUrl() throws Exception {
        String response = mvc.perform(get("/api/members/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").isString())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return URI.create(JsonPath.read(response, "$.profileImageUrl"));
    }

    private HttpResponse<byte[]> download(URI url) throws Exception {
        try (HttpClient http =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            return http.send(
                    HttpRequest.newBuilder(url)
                            .timeout(Duration.ofSeconds(10))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }

    private byte[] objectBytes(String key) {
        return s3.getObjectAsBytes(request -> request.bucket(BUCKET).key(key)).asByteArray();
    }

    private boolean objectExists(String key) {
        return s3.listObjectsV2(request -> request.bucket(BUCKET).prefix(key)).contents().stream()
                .anyMatch(object -> object.key().equals(key));
    }

    private List<String> pendingProfileKeys() {
        return jdbc.sql("""
            SELECT object_key FROM member_profile_image_cleanup
            WHERE member_id = :id AND object_key LIKE 'member/profile/%'
            ORDER BY object_key
            """)
                .param("id", UUID.fromString(MEMBER_ID))
                .query(String.class)
                .list();
    }

    private String cleanupPurpose(String key) {
        return jdbc.sql("SELECT purpose FROM member_profile_image_cleanup WHERE object_key = :key")
                .param("key", key)
                .query(String.class)
                .single();
    }

    private Instant deleteAfter(String key) {
        return jdbc.sql("SELECT delete_after FROM member_profile_image_cleanup WHERE object_key = :key")
                .param("key", key)
                .query((rs, row) -> rs.getTimestamp(1).toInstant())
                .single();
    }

    private void assertUploadDeletionDelayed(String key) {
        assertThat(cleanupPurpose(key)).isEqualTo("DELETE");
        assertThat(deleteAfter(key))
                .isAfter(Instant.now())
                .isBefore(Instant.now().plusSeconds(601));
        assertThat(jdbc.sql("SELECT confirm_until IS NULL FROM member_profile_image_cleanup WHERE object_key = :key")
                        .param("key", key)
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    private void assertRetainedClone(String key) {
        assertThat(cleanupPurpose(key)).isEqualTo("DELETE");
        assertThat(jdbc.sql("""
            SELECT delete_after - created_at = INTERVAL '1 hour' AND confirm_until IS NULL
            FROM member_profile_image_cleanup WHERE object_key = :key
            """).param("key", key).query(Boolean.class).single())
                .isTrue();
        assertThat(deleteAfter(key)).isAfter(Instant.now());
    }

    private void forceDue(String key) {
        jdbc.sql("UPDATE member_profile_image_cleanup SET delete_after = :past WHERE object_key = :key")
                .param("past", Timestamp.from(Instant.now().minusSeconds(60)))
                .param("key", key)
                .update();
    }

    private long cleanupCount(String objectKey) {
        return jdbc.sql("SELECT count(*) FROM member_profile_image_cleanup WHERE object_key = :key")
                .param("key", objectKey)
                .query(Long.class)
                .single();
    }

    private String storedKey() {
        return jdbc.sql("SELECT profile_image_key FROM member_profile WHERE member_id = :id")
                .param("id", UUID.fromString(MEMBER_ID))
                .query((rs, row) -> rs.getString(1))
                .optional()
                .orElse(null);
    }

    private String nickname() {
        return "N" + UUID.randomUUID().toString().replace("-", "").substring(0, 11);
    }

    private record Upload(String objectKey, URI url, Map<String, String> headers) {
        @Override
        public String toString() {
            return "Upload[objectKey=" + objectKey + ", url=***, headers=" + headers + "]";
        }
    }
}
