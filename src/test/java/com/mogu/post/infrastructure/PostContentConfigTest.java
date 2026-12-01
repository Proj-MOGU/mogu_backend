package com.mogu.post.infrastructure;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

class PostContentConfigTest {
    @Test
    @DisplayName("주석과 빈 줄을 무시하고 항목은 정규화한다")
    void ignoresCommentsAndEmptyLines() {
        // given
        var resource = resource("# 목록\n\n ＦＵＣＫ \n씨 발\n");
        // when / then
        assertThat(PostContentConfig.load(resource)).containsExactlyInAnyOrder("fuck", "씨발");
    }

    @Test
    @DisplayName("정규화 후 두 글자 미만인 항목은 파일명과 줄 번호만 남기고 실패한다")
    void rejectsShortNormalizedEntry() {
        // given
        var resource = resource("# 목록\n가 !\n");
        // when / then
        assertThatIllegalStateException()
                .isThrownBy(() -> PostContentConfig.load(resource))
                .withMessage("test.txt:2");
    }

    @Test
    @DisplayName("없는 목록 파일은 앱 시작을 실패시킨다")
    void rejectsMissingResource() {
        // given
        var resource = new ClassPathResource("post/missing.txt");
        // when / then
        assertThatIllegalStateException()
                .isThrownBy(() -> PostContentConfig.load(resource))
                .withMessage("missing.txt:0");
    }

    private ByteArrayResource resource(String text) {
        return new ByteArrayResource(text.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "test.txt";
            }
        };
    }
}
