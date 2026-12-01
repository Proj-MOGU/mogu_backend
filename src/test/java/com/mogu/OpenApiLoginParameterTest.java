package com.mogu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenApiLoginParameterTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @ParameterizedTest
    @CsvSource({
        "query,memberId",
        "query,operatorId",
        "header,memberId",
        "header,operatorId",
        "cookie,memberId",
        "cookie,operatorId"
    })
    @DisplayName("query와 header와 cookie에 노출된 회원 및 운영자 식별자를 찾는다")
    void detectsExposedLoginParameters(String location, String name) {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{"get":{"parameters":[{"in":"%s","name":"%s"}]}}}}
            """.formatted(location, name));

        // when
        List<String> exposed = OpenApiSpecTest.loginParametersExposed(spec);

        // then
        assertThat(exposed).containsExactly("GET /api/items " + name);
    }

    @Test
    @DisplayName("경로 식별자와 다른 이름의 query 매개변수는 허용한다")
    void ignoresPathParametersAndOtherQueryNames() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/members/{memberId}":{"get":{"parameters":[
              {"in":"path","name":"memberId"},
              {"in":"path","name":"operatorId"},
              {"in":"query","name":"nickname"}
            ]}}}}
            """);

        // when
        List<String> exposed = OpenApiSpecTest.loginParametersExposed(spec);

        // then
        assertThat(exposed).isEmpty();
    }

    @Test
    @DisplayName("노출 목록은 입력 순서와 관계없이 문자열 순으로 정렬한다")
    void sortsExposedParameters() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{
              "/api/z":{"get":{"parameters":[{"in":"query","name":"memberId"}]}},
              "/api/a":{
                "put":{"parameters":[{"in":"query","name":"memberId"}]},
                "get":{"parameters":[
                  {"in":"header","name":"operatorId"},{"in":"cookie","name":"memberId"}
                ]}
              }
            }}
            """);

        // when
        List<String> exposed = OpenApiSpecTest.loginParametersExposed(spec);

        // then
        assertThat(exposed)
                .containsExactly(
                        "GET /api/a memberId", "GET /api/a operatorId", "GET /api/z memberId", "PUT /api/a memberId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"get", "put", "post", "delete", "patch", "head", "options", "trace"})
    @DisplayName("모든 HTTP operation의 매개변수를 검사한다")
    void checksEveryHttpMethod(String method) {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{"%s":{"parameters":[{"in":"query","name":"memberId"}]}}}}
            """.formatted(method));

        // when
        List<String> exposed = OpenApiSpecTest.loginParametersExposed(spec);

        // then
        assertThat(exposed).containsExactly(method.toUpperCase(Locale.ROOT) + " /api/items memberId");
    }

    @Test
    @DisplayName("매개변수가 없는 operation과 HTTP 메서드가 아닌 키는 무시한다")
    void ignoresMissingParametersAndNonHttpMethodKeys() {
        // given
        JsonNode spec = json.readTree("""
            {"paths":{"/api/items":{
              "parameters":[{"in":"query","name":"memberId"}],
              "x-internal":{"parameters":[{"in":"query","name":"operatorId"}]},
              "get":{}
            }}}
            """);

        // when
        List<String> exposed = OpenApiSpecTest.loginParametersExposed(spec);

        // then
        assertThat(exposed).isEmpty();
    }
}
