package com.mogu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@Testcontainers
class OpenApiSpecTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private final MockMvc mvc;
    private final JsonMapper json = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    @Autowired
    OpenApiSpecTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    @DisplayName("API 스펙을 openapi/openapi.json 으로 저장한다")
    void writesDeterministicOpenApiSpec() throws Exception {
        // given / when
        byte[] first = generateSpec();
        byte[] second = generateSpec();
        // then
        assertThat(second).isEqualTo(first);
        JsonNode spec = json.readTree(first);
        List<String> missingSuccessResponses = operationsWithoutSuccessResponse(spec);
        assertThat(missingSuccessResponses)
                .as(missingSuccessResponseMessage(missingSuccessResponses))
                .isEmpty();
        List<String> exposed = loginParametersExposed(spec);
        assertThat(exposed)
                .as(
                        "인증이 채우는 매개변수가 요청 파라미터로 노출됨: %s. @LoginMember·@LoginOperator 매개변수는 공통 springdoc 설정이 숨긴다."
                                + " 설정(OpenApiConfig)을 확인한다.",
                        exposed)
                .isEmpty();
        assertThat(spec.path("paths").propertyNames())
                .allSatisfy(path -> assertThat(path).startsWith("/api/"));
        for (String path : List.of("nonce", "login/{provider}", "refresh", "logout")) {
            JsonNode operation = spec.path("paths").path("/api/auth/" + path).path("post");
            assertThat(operation.isMissingNode()).as(path).isFalse();
            assertThat(operation.path("security").isArray()).as(path).isTrue();
            assertThat(operation.path("security").size()).as(path).isZero();
        }
        for (String path : List.of("mock-identity-verifications", "identity-verification")) {
            assertThat(spec.path("paths").path("/api/auth/" + path).path("post").path("security"))
                    .isEqualTo(json.readTree("[{\"registrationToken\":[]}]"));
        }
        for (String path : List.of(
                "nonce",
                "login/{provider}",
                "refresh",
                "logout",
                "identity-verification",
                "mock-identity-verifications")) {
            var limited = spec.path("paths")
                    .path("/api/auth/" + path)
                    .path("post")
                    .path("responses")
                    .path("429");
            assertThat(limited.path("description").asText()).contains("AUTH_TOO_MANY_REQUESTS");
            assertThat(limited.path("headers").has("Retry-After")).isTrue();
        }
        assertThat(spec.path("security")).isEqualTo(json.readTree("[{\"accessToken\":[]}]"));
        JsonNode account = spec.path("paths").path("/api/auth/me/account").path("get");
        assertThat(account.isMissingNode()).isFalse();
        assertThat(account.has("security") ? account.path("security") : spec.path("security"))
                .isEqualTo(json.readTree("[{\"accessToken\":[]}]"));
        assertThat(spec.path("servers")).isEqualTo(json.readTree("[{\"url\":\"/\"}]"));
        Path target = Path.of("openapi", "openapi.json");
        Files.createDirectories(target.getParent());
        Files.write(target, first);
        assertThat(Files.readAllBytes(target)).isEqualTo(second);
    }

    @Test
    @DisplayName("개별 숨김 어노테이션 없는 내 정보 API의 회원 식별자는 스펙에 노출되지 않는다")
    void hidesLoginMemberInMyProfileOperations() throws Exception {
        // given / when
        JsonNode spec = json.readTree(generateSpec());

        // then
        for (String method : List.of("get", "put")) {
            JsonNode operation = spec.path("paths").path("/api/members/me").path(method);
            assertThat(operation.isMissingNode())
                    .as(method + " /api/members/me")
                    .isFalse();
            for (JsonNode parameter : operation.path("parameters")) {
                assertThat(parameter.path("name").asText()).isNotEqualTo("memberId");
            }
        }
        assertThat(loginParametersExposed(spec)).isEmpty();
    }

    static List<String> loginParametersExposed(JsonNode spec) {
        List<String> exposed = new ArrayList<>();
        JsonNode paths = spec.path("paths");
        for (String path : paths.propertyNames()) {
            for (String method : List.of("delete", "get", "head", "options", "patch", "post", "put", "trace")) {
                for (JsonNode parameter : paths.path(path).path(method).path("parameters")) {
                    String location = parameter.path("in").asText();
                    String name = parameter.path("name").asText();
                    if (List.of("query", "header", "cookie").contains(location)
                            && List.of("memberId", "operatorId").contains(name)) {
                        exposed.add(method.toUpperCase(Locale.ROOT) + " " + path + " " + name);
                    }
                }
            }
        }
        return exposed.stream().sorted().toList();
    }

    static String missingSuccessResponseMessage(List<String> missing) {
        return ("성공 응답(2xx)이 없는 엔드포인트: %s. 컨트롤러 클래스에 @ApiResponse를 붙이면 springdoc이 기본 200 응답을 만들지 않는다. "
                        + "메서드에 @ApiResponse(responseCode = \"200\" 등)로 성공 응답을 명시한다. 참고: 트러블슈팅 TS-0005")
                .formatted(missing);
    }

    static List<String> operationsWithoutSuccessResponse(JsonNode spec) {
        List<String> missing = new ArrayList<>();
        JsonNode paths = spec.path("paths");
        for (String path : paths.propertyNames().stream().sorted().toList()) {
            for (String method : List.of("delete", "get", "head", "options", "patch", "post", "put", "trace")) {
                JsonNode operation = paths.path(path).path(method);
                if (operation.isMissingNode()) {
                    continue;
                }
                boolean hasSuccessResponse = operation.path("responses").propertyNames().stream()
                        .anyMatch(code -> code.matches("2[0-9]{2}|2XX"));
                if (!hasSuccessResponse) {
                    missing.add(method.toUpperCase(Locale.ROOT) + " " + path);
                }
            }
        }
        return missing;
    }

    private byte[] generateSpec() throws Exception {
        String body = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        // Map으로 읽어 모든 중첩 객체의 키를 정렬하고 배열 순서는 유지한다.
        Object document = json.readValue(body, Object.class);
        var printer = new DefaultPrettyPrinter()
                .withObjectIndenter(new DefaultIndenter("  ", "\n"))
                .withArrayIndenter(new DefaultIndenter("  ", "\n"));
        return (json.writer().with(printer).writeValueAsString(document) + "\n").getBytes(StandardCharsets.UTF_8);
    }
}
