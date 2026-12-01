package com.mogu.post.api;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mogu.common.auth.WithLoginMember;
import com.mogu.common.post.PostId;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostErrorCode;
import com.mogu.post.domain.PostStatus;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.RecruitmentPost;
import com.mogu.post.domain.RecruitmentPostDraft;
import com.mogu.post.domain.RecruitmentPostRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class PostControllerTest {
    private final MockMvc mvc;

    @MockitoBean
    private RecruitmentPostRepository repository;

    @Autowired
    PostControllerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    @TestBean(name = "postClock", methodName = "fixedClock")
    private Clock clock;

    static Clock fixedClock() {
        return CLOCK;
    }

    private String body(String type) {
        return """
            {"type":"GROUP_BUY","title":"감자 공구","body":"나누어요","capacity":4,
            "sharePrice":5000,"deadline":"2026-12-01T01:00:00Z","joinMode":"APPROVAL",
            "productName":"감자","productCategory":"FOOD",
            "place":{"placeType":"%s","placeName":"비밀 장소","latitude":37.5665,"longitude":126.978},
            "authorId":"00000000-0000-7000-8000-000000000099","currentCount":10,"status":"CANCELED"}
            """.formatted(type);
    }

    @Test
    @DisplayName("로그인하지 않으면 등록과 조회 모두 거부한다")
    void rejectsAnonymousRequests() throws Exception {
        // given / when / then
        mvc.perform(post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(body("PUBLIC")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/posts/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    @WithLoginMember
    @DisplayName("요청 작성자와 현재 인원과 상태를 무시하고 로그인 회원으로 등록한다")
    void ignoresClientOwnedServerFields() throws Exception {
        // given
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(true);
        var captor = org.mockito.ArgumentCaptor.forClass(RecruitmentPost.class);
        // when
        var result = mvc.perform(
                post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(body("PUBLIC")));
        // then
        var response = result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.postId").isString())
                .andReturn()
                .getResponse();
        verify(repository).save(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.authorId()).isEqualTo(AUTHOR);
        assertThat(saved.currentCount()).isEqualTo(1);
        assertThat(saved.status()).isEqualTo(PostStatus.RECRUITING);
        assertThat(response.getHeader("Location")).isEqualTo("/api/posts/" + saved.id());
    }

    @Test
    @WithLoginMember
    @DisplayName("주거지 응답은 장소 종류만 포함하고 모든 이름과 좌표를 숨긴다")
    void hidesResidenceLocation() throws Exception {
        // given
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
                place(PlaceType.RESIDENCE));
        var post = RecruitmentPost.create(AUTHOR, input, NOW);
        when(repository.findById(post.id())).thenReturn(Optional.of(post));
        // when
        var result = mvc.perform(get("/api/posts/" + post.id()));
        // then
        var response = result.andExpect(status().isOk())
                .andExpect(jsonPath("$.place.placeType").value("RESIDENCE"))
                .andExpect(jsonPath("$.storeName").doesNotExist())
                .andExpect(jsonPath("$.foodCategory").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(JsonMapper.builder().build().readTree(response).path("place").size())
                .isEqualTo(1);
        assertThat(response)
                .doesNotContain("latitude", "longitude", "Latitude", "Longitude", "placeName", "blurred", "동네 공원");
    }

    @Test
    @WithLoginMember
    @DisplayName("없는 식별자와 UUID 아닌 식별자는 동일한 404 응답이다")
    void returnsSameNotFoundForMissingAndMalformedIds() throws Exception {
        // given
        when(repository.findById(any())).thenReturn(Optional.empty());
        // when
        var missing = mvc.perform(get("/api/posts/" + UUID.randomUUID()));
        var invalid = mvc.perform(get("/api/posts/not-a-uuid"));
        var shortened = mvc.perform(get("/api/posts/1-1-1-1-1"));
        // then
        String expected = missing.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        invalid.andExpect(status().isNotFound()).andExpect(content().json(expected));
        shortened.andExpect(status().isNotFound()).andExpect(content().json(expected));
    }

    @Test
    @WithLoginMember
    @DisplayName("대문자와 대소문자가 섞인 UUID로 조회해도 같은 글을 200으로 반환한다")
    void returnsSamePostForUppercaseAndMixedCaseUuid() throws Exception {
        // given: a fixed ID guarantees the request actually contains both uppercase and lowercase letters.
        String mixedCaseId = "aBcDeFaB-cDeF-4aBc-8dEf-aBcDeFaBcDeF";
        PostId id = PostId.from(mixedCaseId);
        var original = RecruitmentPost.create(AUTHOR, draft(), NOW);
        var saved = RecruitmentPost.reconstitute(
                id,
                original.authorId(),
                original.type(),
                original.title(),
                original.body(),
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
        when(repository.findById(id)).thenReturn(Optional.of(saved));
        var canonical = mvc.perform(get("/api/posts/" + id))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        // when / then
        for (String requestId : java.util.List.of(id.toString().toUpperCase(java.util.Locale.ROOT), mixedCaseId)) {
            mvc.perform(get("/api/posts/" + requestId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.postId").value(id.toString()))
                    .andExpect(content().json(canonical));
        }
        verify(repository, times(3)).findById(id);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(PostType.class)
    @WithLoginMember
    @DisplayName("유형별 필드만 반환하고 공개 장소의 이름과 좌표 및 기본 응답 필드를 제공한다")
    void exposesPublicPlaceAndTypeSpecificFields(PostType type) throws Exception {
        // given
        var post = RecruitmentPost.create(AUTHOR, draft(type, "제목", 2, 1, NOW.plusSeconds(600)), NOW);
        when(repository.findById(post.id())).thenReturn(Optional.of(post));
        // when
        var result = mvc.perform(get("/api/posts/" + post.id()));
        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value(type.name()))
                .andExpect(jsonPath("$.authorId").value(AUTHOR.toString()))
                .andExpect(jsonPath("$.capacity").value(2))
                .andExpect(jsonPath("$.currentCount").value(1))
                .andExpect(jsonPath("$.sharePrice").value(1))
                .andExpect(jsonPath("$.joinMode").value("APPROVAL"))
                .andExpect(jsonPath("$.status").value("RECRUITING"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.updatedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.place.placeName").value("동네 공원"))
                .andExpect(jsonPath("$.place.latitude").value(37.5665))
                .andExpect(jsonPath("$.place.longitude").value(126.978))
                .andExpect(jsonPath("$.place.blurredLatitude").doesNotExist());
        if (type == PostType.GROUP_BUY)
            result.andExpect(jsonPath("$.productName").value("감자"))
                    .andExpect(jsonPath("$.productCategory").value("FOOD"))
                    .andExpect(jsonPath("$.storeName").doesNotExist())
                    .andExpect(jsonPath("$.foodCategory").doesNotExist());
        else
            result.andExpect(jsonPath("$.storeName").value("동네 식당"))
                    .andExpect(jsonPath("$.foodCategory").value("KOREAN"))
                    .andExpect(jsonPath("$.productName").doesNotExist())
                    .andExpect(jsonPath("$.productCategory").doesNotExist());
        var json = JsonMapper.builder()
                .build()
                .readTree(result.andReturn().getResponse().getContentAsString());
        assertThat(json.has("closedAt")).isTrue();
        assertThat(json.path("closedAt").isNull()).isTrue();
    }

    @Test
    @WithLoginMember
    @DisplayName("필수값 누락과 지원하지 않는 유형과 잘못된 타입은 공통 입력 오류이다")
    void rejectsMalformedInputs() throws Exception {
        // given
        var inputs = java.util.List.of(
                "{}",
                body("PUBLIC").replace("\"productName\":\"감자\",", ""),
                body("PUBLIC").replace("\"productCategory\":\"FOOD\",", ""),
                body("PUBLIC").replace("GROUP_BUY", "SUBSCRIPTION"),
                body("PUBLIC").replace("\"GROUP_BUY\"", "0"),
                body("PUBLIC").replace("5000", "{}"),
                body("PUBLIC").replace("\"2026-12-01T01:00:00Z\"", "12345"),
                body("PUBLIC").replace("5000", "1.5"),
                body("PUBLIC").replace("5000", "\"5000\""),
                body("PUBLIC").replace("\"capacity\":4", "\"capacity\":2.5"),
                body("PUBLIC").replace("\"title\":\"감자 공구\"", "\"title\":123"),
                body("PUBLIC").replace("37.5665", "\"37.5665\""),
                body("PUBLIC").replace("\"productName\":\"감자\"", "\"productName\":null"));
        // when / then
        for (String input : inputs)
            mvc.perform(post("/api/posts")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(input))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(repository);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"sharePrice,5000,9223372036854775808", "capacity,4,2147483648"})
    @WithLoginMember
    @DisplayName("금액과 인원의 정수 타입 범위를 넘는 값은 서버 오류 대신 400이다")
    void rejectsIntegerOverflowWithBadRequest(String field, String original, String overflow) throws Exception {
        // given
        String input = body("PUBLIC").replace("\"" + field + "\":" + original, "\"" + field + "\":" + overflow);
        // when / then
        mvc.perform(post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"));
        verifyNoInteractions(repository);
    }

    @Test
    @WithLoginMember
    @DisplayName("도메인 규칙 위반은 규칙별 오류 코드로 반환한다")
    void returnsRuleSpecificError() throws Exception {
        // given
        String input = body("PUBLIC").replace("\"capacity\":4", "\"capacity\":1");
        // when / then
        mvc.perform(post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("POST_INVALID_CAPACITY"));
        verifyNoInteractions(repository);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(
            value = PostErrorCode.class,
            names = {"CREATE_TOO_FREQUENT", "ACTIVE_LIMIT_EXCEEDED", "FORBIDDEN_WORD_TITLE"})
    @WithLoginMember
    @DisplayName("악용 방지 429와 409 및 400은 코드와 고정 메시지만 반환하고 걸린 단어를 숨긴다")
    void returnsAbuseErrorWithoutRejectedContent(PostErrorCode expected) throws Exception {
        // given
        when(repository.tryLockAuthor(AUTHOR)).thenReturn(expected != PostErrorCode.CREATE_TOO_FREQUENT);
        if (expected == PostErrorCode.ACTIVE_LIMIT_EXCEEDED) {
            when(repository.countRecruiting(any(), any())).thenReturn(5L);
        }
        String input = expected == PostErrorCode.FORBIDDEN_WORD_TITLE
                ? body("PUBLIC").replace("감자 공구", "씨 발")
                : body("PUBLIC");
        // when
        var response = mvc.perform(
                post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(input));
        // then
        String content = response.andExpect(status().is(expected.status().value()))
                .andExpect(jsonPath("$.code").value(expected.code()))
                .andExpect(jsonPath("$.message").value(expected.message()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(content).doesNotContain("씨 발", "씨발", "감자 공구", "비밀 장소", "37.5665", "126.978");
        verify(repository, never()).save(any());
    }
}
