package com.mogu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenApiSuccessResponseTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    @DisplayName("성공 응답이 없는 엔드포인트만 찾고 숫자 코드와 범위 코드를 허용한다")
    void findsOnlyOperationsWithoutSuccessResponse() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{
              "get":{"responses":{"401":{}}},
              "post":{"responses":{"204":{}}},
              "put":{"responses":{"2XX":{}}},
              "patch":{"responses":{"200":{},"400":{}}},
              "delete":{"responses":{"201":{}}}
            }}}
            """);

        // when
        List<String> missing = OpenApiSpecTest.operationsWithoutSuccessResponse(spec);

        // then
        assertThat(missing).containsExactly("GET /api/items");
    }

    @Test
    @DisplayName("경로의 매개변수와 메서드가 아닌 키는 무시한다")
    void ignoresNonHttpMethodKeys() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{
              "parameters":[{"name":"id","in":"query"}],
              "summary":"항목",
              "description":"항목 경로",
              "$ref":"#/components/pathItems/Items",
              "servers":[{"url":"/"}],
              "x-internal":{},
              "get":{"responses":{"200":{}}}
            }}}
            """);

        // when
        List<String> missing = OpenApiSpecTest.operationsWithoutSuccessResponse(spec);

        // then
        assertThat(missing).isEmpty();
    }

    @Test
    @DisplayName("누락 목록은 입력 순서와 관계없이 경로와 메서드 순으로 정렬한다")
    void sortsByPathThenMethod() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{
              "/api/z":{"post":{"responses":{"400":{}}},"get":{"responses":{}}},
              "/api/a":{"put":{"responses":{}},"delete":{"responses":{"500":{}}}}
            }}
            """);

        // when
        List<String> missing = OpenApiSpecTest.operationsWithoutSuccessResponse(spec);

        // then
        assertThat(missing).containsExactly("DELETE /api/a", "PUT /api/a", "GET /api/z", "POST /api/z");
    }

    @ParameterizedTest
    @ValueSource(strings = {"get", "put", "post", "delete", "patch", "head", "options", "trace"})
    @DisplayName("모든 HTTP 메서드에서 응답 항목이 없으면 누락으로 찾는다")
    void detectsMissingResponsesForEveryHttpMethod(String method) {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{"%s":{}}}}
            """.formatted(method));

        // when
        List<String> missing = OpenApiSpecTest.operationsWithoutSuccessResponse(spec);

        // then
        assertThat(missing).containsExactly(method.toUpperCase(Locale.ROOT) + " /api/items");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "20", "2000", "2xx", "2AA", "default", "1XX", "300"})
    @DisplayName("세 자리 숫자 코드와 대문자 범위 코드 이외에는 성공 응답으로 인정하지 않는다")
    void rejectsInvalidSuccessResponseCodes(String code) {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{"get":{"responses":{"%s":{}}}}}}
            """.formatted(code));

        // when
        List<String> missing = OpenApiSpecTest.operationsWithoutSuccessResponse(spec);

        // then
        assertThat(missing).containsExactly("GET /api/items");
    }

    @Test
    @DisplayName("실패 메시지에 누락된 엔드포인트와 해결 방법을 안내한다")
    void includesMissingOperationsAndRemedyInFailureMessage() {
        // given
        List<String> missing = List.of("GET /api/a", "POST /api/b");

        // when
        String message = OpenApiSpecTest.missingSuccessResponseMessage(missing);

        // then
        assertThat(message).contains("GET /api/a", "POST /api/b", "@ApiResponse(responseCode = \"200\"", "TS-0005");
    }
}
