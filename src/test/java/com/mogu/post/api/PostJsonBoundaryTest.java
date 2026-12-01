package com.mogu.post.api;

import static com.mogu.post.PostFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mogu.common.auth.LoginMember;
import com.mogu.common.error.GlobalExceptionHandler;
import com.mogu.post.application.RecruitmentPostService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class PostJsonBoundaryTest {
    @ParameterizedTest
    @CsvSource({"sharePrice,9223372036854775808", "capacity,2147483648"})
    @DisplayName("정수 범위를 넘는 JSON 숫자는 공통 입력 오류 400이며 서비스를 호출하지 않는다")
    void rejectsOverflowBeforeCallingService(String field, String value) throws Exception {
        // given: member injection is fixed; this test only checks JSON conversion and error handling.
        var service = mock(RecruitmentPostService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new PostController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(LoginMember.class);
                    }

                    @Override
                    public Object resolveArgument(
                            MethodParameter parameter,
                            ModelAndViewContainer model,
                            NativeWebRequest request,
                            WebDataBinderFactory binder) {
                        return AUTHOR;
                    }
                })
                .build();
        // when / then
        mvc.perform(post("/api/posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"" + field + "\":" + value + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_INPUT"))
                .andExpect(result ->
                        assertThat(result.getResolvedException()).isInstanceOf(HttpMessageNotReadableException.class));
        verifyNoInteractions(service);
    }
}
