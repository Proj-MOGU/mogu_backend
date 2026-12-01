package com.mogu.post.infrastructure;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.post.PostId;
import com.mogu.post.application.RecruitmentPostService;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostDraft;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PostAbusePreventionIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    @TestBean(name = "postClock", methodName = "fixedClock")
    private Clock clock;

    static Clock fixedClock() {
        return CLOCK;
    }

    private final RecruitmentPostService service;
    private final JdbcTemplate jdbc;
    private MemberId author;

    @Autowired
    PostAbusePreventionIntegrationTest(RecruitmentPostService service, JdbcTemplate jdbc) {
        this.service = service;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void prepareAuthor() {
        author = new MemberId(UUID.randomUUID());
    }

    @ParameterizedTest
    @CsvSource({"59,false,false", "60,false,true", "59,true,false"})
    @DisplayName("등록 간격은 삭제 글도 포함하고 정확히 60초부터 허용한다")
    void enforcesCreationInterval(int seconds, boolean deleted, boolean allowed) {
        // given
        var d = draft();
        var previous = new RecruitmentPostDraft(
                d.type(),
                "이전 글",
                "이전에 등록한 내용입니다",
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                d.storeName(),
                d.foodCategory(),
                d.place());
        seed(author, NOW.minusSeconds(seconds), previous, "CLOSED", NOW.minusSeconds(1), deleted);
        // when / then
        assertCreation(allowed, PostErrorCode.CREATE_TOO_FREQUENT);
    }

    @ParameterizedTest
    @CsvSource({"10,false", "9,true"})
    @DisplayName("24시간 등록 한도는 삭제 글 두 개도 포함해 열 개부터 거절한다")
    void countsDeletedPostsTowardDailyLimit(int count, boolean allowed) {
        // given
        for (int i = 0; i < count; i++) {
            seed(
                    author,
                    NOW.minusSeconds(120L * (i + 1)),
                    withText("title", "이전 글 " + i),
                    "CLOSED",
                    NOW.minusSeconds(1),
                    i < 2);
        }
        // when / then
        assertCreation(allowed, PostErrorCode.DAILY_LIMIT_EXCEEDED);
    }

    @ParameterizedTest
    @ValueSource(longs = {86400, 86401})
    @DisplayName("24시간 경계와 그 이전의 등록은 하루 한도에 포함하지 않는다")
    void excludesPostsAtOrBeforeDailyWindow(long age) {
        // given
        for (int i = 0; i < 9; i++) {
            seed(
                    author,
                    NOW.minusSeconds(120L * (i + 1)),
                    withText("title", "이전 글 " + i),
                    "CLOSED",
                    NOW.minusSeconds(1),
                    false);
        }
        seed(author, NOW.minusSeconds(age), withText("title", "오래된 글"), "CLOSED", NOW.minusSeconds(1), false);
        // when / then
        assertCreation(true, PostErrorCode.DAILY_LIMIT_EXCEEDED);
    }

    @ParameterizedTest
    @CsvSource({
        "RECRUITING,3600,false,false",
        "RECRUITING,-1,false,true",
        "RECRUITING,0,false,true",
        "FILLED,3600,false,true",
        "RECRUITING,3600,true,true"
    })
    @DisplayName("모집 중 다섯 개는 거절하고 마감 모집완료 삭제 글은 모집 수에서 제외한다")
    void countsOnlyActiveRecruitingPosts(String status, int deadlineOffset, boolean deleted, boolean allowed) {
        // given
        for (int i = 0; i < 4; i++) {
            seed(
                    author,
                    NOW.minusSeconds(120L * (i + 1)),
                    withText("title", "모집 글 " + i),
                    "RECRUITING",
                    NOW.plusSeconds(3600),
                    false);
        }
        seed(
                author,
                NOW.minusSeconds(600),
                withText("title", "다섯 번째 글"),
                status,
                NOW.plusSeconds(deadlineOffset),
                deleted);
        // when / then
        assertCreation(allowed, PostErrorCode.ACTIVE_LIMIT_EXCEEDED);
    }

    @ParameterizedTest
    @CsvSource({
        "120,false,false,false",
        "120,true,false,false",
        "120,false,true,true",
        "86400,false,false,true",
        "86401,false,false,true"
    })
    @DisplayName("24시간 안 정규화한 같은 글은 삭제해도 거절하고 다른 회원과 오래된 글은 허용한다")
    void rejectsNormalizedDuplicateWithinWindow(long age, boolean deleted, boolean otherAuthor, boolean allowed) {
        // given
        var d = draft();
        var variant = new RecruitmentPostDraft(
                d.type(),
                "감자공구!!",
                "함께 나눠요 모집합니다.",
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                null,
                null,
                d.place());
        seed(
                otherAuthor ? new MemberId(UUID.randomUUID()) : author,
                NOW.minusSeconds(age),
                variant,
                "CLOSED",
                NOW.minusSeconds(1),
                deleted);
        // when / then
        assertCreation(allowed, PostErrorCode.DUPLICATED);
    }

    @Test
    @DisplayName("저장된 지문은 64자 소문자 SHA-256이며 도메인 계산값과 같다")
    void persistsContentFingerprint() {
        // given
        var d = draft();
        var expected = RecruitmentPost.create(author, d, NOW).contentFingerprint();
        // when
        var id = service.createPost(author, d);
        // then
        assertThat(jdbc.queryForObject(
                        "SELECT content_fingerprint FROM post_recruitment WHERE id = ?", String.class, id.value()))
                .matches("[0-9a-f]{64}")
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("내용 검사 거절 직후 정상 등록은 성공하며 거절한 글은 한도에 세지 않는다")
    void rejectedContentDoesNotConsumeLimits() {
        // given
        long before = count(author);
        // when
        assertThatThrownBy(() -> service.createPost(author, withText("title", "씨발")))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.FORBIDDEN_WORD_TITLE));
        // then
        assertThat(count(author)).isEqualTo(before);
        assertThat(service.createPost(author, draft())).isNotNull();
        assertThat(count(author)).isEqualTo(before + 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("동시에 같은 회원은 한 건만 저장하고 다른 두 회원은 둘 다 저장한다")
    void serializesConcurrentRequestsPerAuthor(boolean sameAuthor) throws Exception {
        // given
        MemberId secondAuthor = sameAuthor ? author : new MemberId(UUID.randomUUID());
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(attempt(author, "첫 번째 글", ready, start));
            var second = executor.submit(attempt(secondAuthor, "두 번째 글", ready, start));
            // when
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            // then
            if (sameAuthor) {
                assertThat(results).containsExactlyInAnyOrder("CREATED", PostErrorCode.CREATE_TOO_FREQUENT.code());
                assertThat(count(author)).isEqualTo(1);
            } else {
                assertThat(results).containsOnly("CREATED").hasSize(2);
                assertThat(count(author)).isEqualTo(1);
                assertThat(count(secondAuthor)).isEqualTo(1);
            }
        } finally {
            start.countDown();
        }
    }

    private Callable<String> attempt(MemberId member, String title, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("동시 요청 시작 시간 초과");
            try {
                service.createPost(member, withText("title", title));
                return "CREATED";
            } catch (BusinessException exception) {
                return exception.errorCode().code();
            }
        };
    }

    private void assertCreation(boolean allowed, PostErrorCode expected) {
        long before = count(author);
        if (allowed) {
            assertThat(service.createPost(author, draft())).isNotNull();
            assertThat(count(author)).isEqualTo(before + 1);
        } else {
            assertThatThrownBy(() -> service.createPost(author, draft()))
                    .isInstanceOfSatisfying(
                            BusinessException.class,
                            ex -> assertThat(ex.errorCode()).isEqualTo(expected));
            assertThat(count(author)).isEqualTo(before);
        }
    }

    private long count(MemberId member) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM post_recruitment WHERE author_id = ?", Long.class, member.value());
    }

    private void seed(
            MemberId member,
            Instant createdAt,
            RecruitmentPostDraft content,
            String status,
            Instant deadline,
            boolean deleted) {
        var post = RecruitmentPost.create(member, content, NOW);
        jdbc.update(
                """
                INSERT INTO post_recruitment (id, author_id, type, title, body, capacity, current_count,
                    share_price, deadline, join_mode, status, created_at, updated_at, deleted_at,
                    product_name, product_category, place_type, place_name, latitude, longitude,
                    blurred_latitude, blurred_longitude, content_fingerprint)
                VALUES (?, ?, 'GROUP_BUY', ?, ?, 4, 1, 5000, ?, 'APPROVAL', ?, ?, ?, ?,
                    '감자', 'FOOD', 'PUBLIC', '동네 공원', 37.5665, 126.978, 37.5675, 126.98, ?)
                """,
                PostId.newId().value(),
                member.value(),
                post.title(),
                post.body(),
                Timestamp.from(deadline),
                status,
                Timestamp.from(createdAt),
                Timestamp.from(createdAt),
                deleted ? Timestamp.from(NOW) : null,
                post.contentFingerprint());
    }
}
