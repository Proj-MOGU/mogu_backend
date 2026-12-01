package com.mogu.post.infrastructure;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;

import com.mogu.common.auth.MemberId;
import com.mogu.common.error.BusinessException;
import com.mogu.common.event.RecruitmentPostCreated;
import com.mogu.common.post.PostId;
import com.mogu.post.application.RecruitmentPostService;
import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import com.mogu.post.domain.RecruitmentPlace;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostDraft;
import com.mogu.post.domain.RecruitmentPostRepository;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@RecordApplicationEvents
class RecruitmentPostIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    @TestBean(name = "postClock", methodName = "fixedClock")
    private Clock clock;

    static Clock fixedClock() {
        return CLOCK;
    }

    private MemberId author;

    @BeforeEach
    void prepareAuthor() {
        author = new MemberId(UUID.randomUUID());
    }

    private final RecruitmentPostService service;
    private final RecruitmentPostRepository repository;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    @Autowired
    RecruitmentPostIntegrationTest(
            RecruitmentPostService service,
            RecruitmentPostRepository repository,
            JdbcTemplate jdbc,
            org.springframework.transaction.PlatformTransactionManager manager) {
        this.service = service;
        this.repository = repository;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(manager);
    }

    @ParameterizedTest
    @EnumSource(PostType.class)
    @DisplayName("등록 후 새 트랜잭션에서 모든 필드를 복원하고 이벤트를 정확히 한 번 발행한다")
    void persistsAndRestoresAllFieldsAndPublishesOnce(PostType type, ApplicationEvents events) {
        // given
        var d = draft(type, " 모집 제목 ", 10, 500000, NOW.plusSeconds(3600));
        var input = new RecruitmentPostDraft(
                d.type(),
                d.title(),
                d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                JoinMode.INSTANT,
                d.productName(),
                d.productCategory(),
                d.storeName(),
                d.foodCategory(),
                place(PlaceType.RESIDENCE));
        // when: service transaction commits before the next read transaction
        PostId id = service.createPost(author, input);
        var actual = service.getPost(id.toString()).post();
        // then
        assertThat(actual.id()).isEqualTo(id);
        assertThat(actual.authorId()).isEqualTo(author);
        assertThat(actual.type()).isEqualTo(type);
        assertThat(actual.title()).isEqualTo("모집 제목");
        assertThat(actual.body()).isEqualTo("함께 나눠요\n모집합니다");
        assertThat(actual.capacity()).isEqualTo(10);
        assertThat(actual.currentCount()).isEqualTo(1);
        assertThat(actual.sharePrice()).isEqualTo(500000);
        assertThat(actual.deadline()).isEqualTo(input.deadline());
        assertThat(actual.joinMode()).isEqualTo(JoinMode.INSTANT);
        assertThat(actual.status()).isEqualTo(PostStatus.RECRUITING);
        assertThat(actual.closedAt()).isNull();
        assertThat(actual.createdAt()).isEqualTo(NOW);
        assertThat(actual.updatedAt()).isEqualTo(NOW);
        assertThat(actual.deletedAt()).isNull();
        assertThat(actual.productName()).isEqualTo(type == PostType.GROUP_BUY ? "감자" : null);
        assertThat(actual.productCategory()).isEqualTo(type == PostType.GROUP_BUY ? ProductCategory.FOOD : null);
        assertThat(actual.storeName()).isEqualTo(type == PostType.DELIVERY ? "동네 식당" : null);
        assertThat(actual.foodCategory()).isEqualTo(type == PostType.DELIVERY ? FoodCategory.KOREAN : null);
        assertThat(actual.place())
                .usingRecursiveComparison()
                .withComparatorForType(java.math.BigDecimal::compareTo, java.math.BigDecimal.class)
                .isEqualTo(input.place());
        assertThat(events.stream(RecruitmentPostCreated.class).toList())
                .containsExactly(new RecruitmentPostCreated(
                        id, author, RecruitmentPostCreated.PostType.valueOf(type.name()), NOW));
    }

    @Test
    @DisplayName("소수점 16자리 이상 좌표는 15자리로 절삭해 저장하고 조회와 흐린 좌표는 도메인 계산과 같다")
    void persistsTruncatedCoordinatesAndRestoresDomainGrid() {
        // given
        var expected = RecruitmentPlace.create(
                PlaceType.RESIDENCE,
                "주거지 거래 장소",
                new BigDecimal("37.5723456789123456"),
                new BigDecimal("127.03234567891234567"));
        var d = draft();
        var input = new RecruitmentPostDraft(
                d.type(),
                d.title(),
                d.body(),
                d.capacity(),
                d.sharePrice(),
                d.deadline(),
                d.joinMode(),
                d.productName(),
                d.productCategory(),
                null,
                null,
                expected);
        // when: registration commits before reading through SQL and a new service transaction
        PostId id = service.createPost(author, input);
        var stored = jdbc.queryForMap("""
            SELECT latitude, longitude, blurred_latitude, blurred_longitude
            FROM post_recruitment WHERE id = ?
            """, id.value());
        var actual = service.getPost(id.toString()).post().place();
        // then: these values distinguish truncation from rounding at the sixteenth decimal place
        assertThat((BigDecimal) stored.get("latitude")).isEqualTo(new BigDecimal("37.572345678912345"));
        assertThat((BigDecimal) stored.get("longitude")).isEqualTo(new BigDecimal("127.032345678912345"));
        assertThat((BigDecimal) stored.get("blurred_latitude")).isEqualByComparingTo(expected.blurredLatitude());
        assertThat((BigDecimal) stored.get("blurred_longitude")).isEqualByComparingTo(expected.blurredLongitude());
        assertThat(actual.latitude()).hasScaleOf(15).isEqualTo(expected.latitude());
        assertThat(actual.longitude()).hasScaleOf(15).isEqualTo(expected.longitude());
        assertThat(actual.blurredLatitude()).isEqualByComparingTo(expected.blurredLatitude());
        assertThat(actual.blurredLongitude()).isEqualByComparingTo(expected.blurredLongitude());
        assertThat(actual.blurredLatitude()).isEqualByComparingTo("37.5725");
        assertThat(actual.blurredLongitude()).isEqualByComparingTo("127.035");
    }

    @Test
    @DisplayName("검증 실패 시 행과 등록 이벤트가 생기지 않는다")
    void rejectsInvalidPostWithoutRowOrEvent(ApplicationEvents events) {
        // given
        long count = count();
        var input = draft(PostType.GROUP_BUY, "제목", 1, 1, NOW.plusSeconds(600));
        // when / then
        assertThatThrownBy(() -> service.createPost(author, input)).isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(count);
        assertThat(events.stream(RecruitmentPostCreated.class)).isEmpty();
    }

    @Test
    @DisplayName("이벤트 발행 후 트랜잭션이 롤백되면 모집 글도 저장되지 않는다")
    void rollsBackPostWithOuterTransaction() {
        // given
        long count = count();
        // when
        transactions.executeWithoutResult(tx -> {
            service.createPost(author, draft());
            tx.setRollbackOnly();
        });
        // then
        assertThat(count()).isEqualTo(count);
    }

    @Test
    @DisplayName("삭제 표시된 글은 없는 글과 같은 오류로 조회를 거절한다")
    void hidesDeletedPosts() {
        // given
        PostId id = service.createPost(author, draft());
        jdbc.update(
                "UPDATE post_recruitment SET deleted_at = ? WHERE id = ?", java.sql.Timestamp.from(NOW), id.value());
        // when / then
        assertThat(repository.findById(id)).isEmpty();
        assertThatThrownBy(() -> service.getPost(id.toString()))
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(PostErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("조회에서만 마감 상태를 판단하고 DB의 모집 상태를 바꾸지 않는다")
    void computesExpiredStatusWithoutDatabaseWrite() {
        // given
        PostId id = service.createPost(author, draft());
        jdbc.update("UPDATE post_recruitment SET deadline = ? WHERE id = ?", java.sql.Timestamp.from(NOW), id.value());
        // when
        var result = service.getPost(id.toString());
        // then
        assertThat(result.status()).isEqualTo(PostStatus.CLOSED);
        assertThat(jdbc.queryForObject("SELECT status FROM post_recruitment WHERE id = ?", String.class, id.value()))
                .isEqualTo("RECRUITING");
    }

    @ParameterizedTest
    @CsvSource({"1,1,1", "11,1,1", "2,0,1", "2,3,1", "2,1,0", "2,1,-1", "2,1,500001"})
    @DisplayName("도메인을 우회한 INSERT의 인원과 분담 금액 위반을 DB CHECK가 거절한다")
    void enforcesDatabaseChecks(int capacity, int currentCount, long price) {
        // given
        PostId source = service.createPost(author, draft());
        long count = count();
        String sql = """
            INSERT INTO post_recruitment (id, author_id, type, title, body, capacity, current_count, share_price,
                deadline, join_mode, status, closed_at, created_at, updated_at, deleted_at,
                product_name, product_category, store_name, food_category, place_type, place_name,
                latitude, longitude, blurred_latitude, blurred_longitude)
            SELECT ?, author_id, type, title, body, ?, ?, ?, deadline, join_mode, status, closed_at,
                created_at, updated_at, deleted_at, product_name, product_category, store_name, food_category,
                place_type, place_name, latitude, longitude, blurred_latitude, blurred_longitude
            FROM post_recruitment WHERE id = ?
            """;
        // when / then
        assertThatThrownBy(() -> jdbc.update(sql, UUID.randomUUID(), capacity, currentCount, price, source.value()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class)
                .rootCause()
                .isInstanceOfSatisfying(
                        SQLException.class, ex -> assertThat(ex.getSQLState()).isEqualTo("23514"));
        assertThat(count()).isEqualTo(count);
    }

    @Test
    @DisplayName("같은 식별자로 다시 저장하면 기존 글을 덮어쓰지 않고 실패한다")
    void rejectsDuplicateIdWithoutOverwritingExistingPost() {
        // given: first transaction commits the original post
        PostId id = service.createPost(author, draft());
        var original = service.getPost(id.toString()).post();
        long count = count();
        var duplicate = RecruitmentPost.reconstitute(
                original.id(),
                original.authorId(),
                original.type(),
                "덮어쓴 제목",
                "덮어쓴 본문",
                original.capacity(),
                original.currentCount(),
                original.sharePrice(),
                original.deadline(),
                original.joinMode(),
                original.status(),
                original.closedAt(),
                original.createdAt(),
                original.updatedAt(),
                original.deletedAt(),
                original.productName(),
                original.productCategory(),
                original.storeName(),
                original.foodCategory(),
                original.place());
        // when: a separate transaction attempts an INSERT with the same primary key
        assertThatThrownBy(() -> transactions.executeWithoutResult(tx -> repository.save(duplicate)))
                .isInstanceOfSatisfying(PostInsertException.class, ex -> {
                    assertThat(ex.sqlState()).isEqualTo("23505");
                    assertThat(ex.constraint()).isEqualTo("post_recruitment_pkey");
                    assertThat(ex.getCause()).isNull();
                });
        // then: re-read after rollback, outside the failed persistence context
        assertThat(count()).isEqualTo(count);
        assertThat(service.getPost(id.toString()).post())
                .usingRecursiveComparison()
                .isEqualTo(original);
    }

    @ParameterizedTest
    @CsvSource({"1,23514,ck_post_capacity", "4,23505,post_recruitment_pkey"})
    @DisplayName("주거지 글의 CHECK와 중복 키 저장 실패는 예외 원인 체인에 위치 정보를 남기지 않는다")
    void sanitizesResidenceInsertFailures(int capacity, String state, String constraint) {
        // given
        var residence = RecruitmentPlace.create(
                PlaceType.RESIDENCE,
                "비공개 아파트 101호",
                new BigDecimal("37.572345678912345"),
                new BigDecimal("127.032345678912345"));
        var d = draft();
        PostId id = service.createPost(
                author,
                new RecruitmentPostDraft(
                        d.type(),
                        d.title(),
                        d.body(),
                        d.capacity(),
                        d.sharePrice(),
                        d.deadline(),
                        d.joinMode(),
                        d.productName(),
                        d.productCategory(),
                        null,
                        null,
                        residence));
        var original = service.getPost(id.toString()).post();
        var invalid = RecruitmentPost.reconstitute(
                capacity == 1 ? PostId.newId() : id,
                original.authorId(),
                original.type(),
                original.title(),
                original.body(),
                capacity,
                original.currentCount(),
                original.sharePrice(),
                original.deadline(),
                original.joinMode(),
                original.status(),
                original.closedAt(),
                original.createdAt(),
                original.updatedAt(),
                original.deletedAt(),
                original.productName(),
                original.productCategory(),
                original.storeName(),
                original.foodCategory(),
                residence);
        long count = count();
        // when
        var failure = catchThrowableOfType(
                () -> transactions.executeWithoutResult(tx -> repository.save(invalid)), PostInsertException.class);
        // then
        assertThat(failure).isNotNull();
        assertThat(failure.sqlState()).isEqualTo(state);
        assertThat(failure.constraint()).isEqualTo(constraint);
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            assertThat(cause.getMessage())
                    .doesNotContain(
                            residence.latitude().toPlainString(),
                            residence.longitude().toPlainString(),
                            residence.placeName(),
                            residence.blurredLatitude().toPlainString(),
                            residence.blurredLongitude().toPlainString(),
                            "Failing row contains");
        }
        assertThat(failure.getCause()).isNull();
        assertThat(failure.getSuppressed()).isEmpty();
        assertThat(count()).isEqualTo(count);
    }

    private long count() {
        return jdbc.queryForObject("SELECT count(*) FROM post_recruitment", Long.class);
    }
}
