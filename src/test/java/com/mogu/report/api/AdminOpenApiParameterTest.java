package com.mogu.report.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class AdminOpenApiParameterTest {
    @Test
    @DisplayName("운영 API 문서에 인증으로 주입되는 운영자 ID 매개변수가 없다")
    void excludesOperatorIdFromAdminOperations() throws Exception {
        // given
        ObjectMapper mapper = JsonMapper.builder().build();
        JsonNode paths = mapper.readTree(Files.readString(Path.of("openapi", "openapi.json")))
                .path("paths");
        List<String> methods = List.of("get", "put", "post", "delete", "patch", "head", "options", "trace");

        // when
        List<String> exposed = new ArrayList<>();
        int operations = 0;
        for (String path : paths.propertyNames()) {
            if (!path.startsWith("/api/admin/")) continue;
            JsonNode pathItem = paths.path(path);
            for (String method : methods) {
                JsonNode operation = pathItem.path(method);
                if (operation.isMissingNode()) continue;
                operations++;
                for (JsonNode parameter : pathItem.path("parameters")) {
                    if (parameter.path("name").asText().equals("operatorId")) exposed.add(method + " " + path);
                }
                for (JsonNode parameter : operation.path("parameters")) {
                    if (parameter.path("name").asText().equals("operatorId")) exposed.add(method + " " + path);
                }
            }
        }

        // then
        assertThat(operations).isPositive();
        assertThat(exposed).as("운영자 ID가 노출된 API").isEmpty();
    }
}
