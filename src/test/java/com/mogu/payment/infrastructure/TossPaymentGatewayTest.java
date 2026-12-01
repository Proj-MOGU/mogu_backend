package com.mogu.payment.infrastructure;

import static org.assertj.core.api.Assertions.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mogu.payment.domain.Amount;
import com.mogu.payment.domain.GatewayCancelResult;
import com.mogu.payment.domain.GatewayConfirmResult;
import com.mogu.payment.domain.GatewayInquiryResult;
import com.mogu.payment.domain.PaymentAttemptId;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class TossPaymentGatewayTest {
    private static final String SECRET = "test_sk_dummy";
    private static final PaymentAttemptId ORDER_ID =
            new PaymentAttemptId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final UUID CANCEL_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final OffsetDateTime APPROVED_AT = OffsetDateTime.parse("2026-12-01T10:00:00+09:00");
    private static final String PAYMENT = """
            {"status":"DONE","paymentKey":"response-key","orderId":"response-order","totalAmount":3000000000,
             "balanceAmount":2000000000,"approvedAt":"2026-12-01T10:00:00+09:00",
             "cancels":[{"cancelAmount":100},{"cancelAmount":999999999}]}
            """;
    private HttpServer server;
    private ExecutorService executor;
    private TossPaymentGateway gateway;
    private volatile int responseStatus;
    private volatile String responseBody;
    private final AtomicReference<CapturedRequest> captured = new AtomicReference<>();
    private final CountDownLatch releaseResponse = new CountDownLatch(1);
    private volatile boolean delay;
    private volatile boolean disconnect;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        responseStatus = 200;
        responseBody = PAYMENT;
        server.start();
        gateway = new TossPaymentGateway(properties(SECRET));
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        releaseResponse.countDown();
        server.stop(0);
        executor.shutdownNow();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("confirmCases")
    @DisplayName("승인 분류 표의 모든 응답을 승인과 거절과 모름으로 구분한다")
    void classifiesConfirmResponses(int status, String body, GatewayConfirmResult expected) {
        // given
        respond(status, body);
        // when
        var result = gateway.confirm("request-key", ORDER_ID, new Amount(1000));
        // then
        assertThat(result).isEqualTo(expected);
    }

    static Stream<Arguments> confirmCases() {
        List<Arguments> cases = new ArrayList<>();
        cases.add(Arguments.of(
                200,
                PAYMENT,
                new GatewayConfirmResult.Approved("response-key", "response-order", 3000000000L, APPROVED_AT)));
        for (String status : List.of("READY", "IN_PROGRESS", "WAITING_FOR_DEPOSIT", "NEW_STATUS", "CANCELED"))
            cases.add(Arguments.of(200, paymentStatus(status), new GatewayConfirmResult.Unknown("status")));
        for (String body : List.of("not json", "{}", "null", "[]", "", PAYMENT + " {}"))
            cases.add(Arguments.of(200, body, new GatewayConfirmResult.Unknown("parse")));
        for (String code : List.of(
                "REJECT_CARD_PAYMENT",
                "REJECT_CARD_COMPANY",
                "INVALID_CARD_EXPIRATION",
                "INVALID_STOPPED_CARD",
                "INVALID_CARD_LOST_OR_STOLEN",
                "INVALID_PASSWORD",
                "EXCEED_MAX_DAILY_PAYMENT_COUNT",
                "EXCEED_MAX_PAYMENT_AMOUNT"))
            cases.add(Arguments.of(400, error(code), new GatewayConfirmResult.Declined(code)));
        for (String code : List.of(
                "UNAUTHORIZED_KEY",
                "INVALID_API_KEY",
                "FORBIDDEN_REQUEST",
                "INVALID_REQUEST",
                "NOT_FOUND_PAYMENT_SESSION",
                "INVALID_IDEMPOTENCY_KEY"))
            cases.add(Arguments.of(401, error(code), new GatewayConfirmResult.Rejected(code)));
        for (String code : List.of("IDEMPOTENT_REQUEST_PROCESSING", "INVALID_REQUEST", "REJECT_CARD_PAYMENT"))
            cases.add(Arguments.of(409, error(code), new GatewayConfirmResult.Unknown("http_409")));
        for (String code : List.of("ALREADY_PROCESSED_PAYMENT", "PROVIDER_ERROR"))
            cases.add(Arguments.of(400, error(code), new GatewayConfirmResult.Unknown("code:" + code)));
        for (String body : List.of(error("NEW_ERROR"), "{}", "not json", "{\"code\":123}"))
            cases.add(Arguments.of(400, body, new GatewayConfirmResult.Unknown("code:unknown")));
        for (int status : List.of(500, 502, 503, 504, 599, 201, 204, 302))
            cases.add(
                    Arguments.of(status, error("INVALID_REQUEST"), new GatewayConfirmResult.Unknown("http_" + status)));
        cases.add(Arguments.of(503, error("REJECT_CARD_PAYMENT"), new GatewayConfirmResult.Unknown("http_503")));
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("inquiryCases")
    @DisplayName("조회 분류 표의 모든 응답을 결제와 취소와 미결제와 부재와 모름으로 구분한다")
    void classifiesInquiryResponses(int status, String body, GatewayInquiryResult expected) {
        // given
        respond(status, body);
        // when
        var result = gateway.findByOrderId(ORDER_ID);
        // then
        assertThat(result).isEqualTo(expected);
    }

    static Stream<Arguments> inquiryCases() {
        List<Arguments> cases = new ArrayList<>();
        cases.add(Arguments.of(
                200,
                PAYMENT,
                new GatewayInquiryResult.Paid(
                        "response-key", "response-order", 3000000000L, 2000000000L, APPROVED_AT)));
        for (String status : List.of("CANCELED", "PARTIAL_CANCELED"))
            cases.add(Arguments.of(
                    200,
                    paymentStatus(status),
                    new GatewayInquiryResult.Canceled("response-key", "response-order", 3000000000L, 2000000000L)));
        for (String status : List.of("ABORTED", "EXPIRED"))
            cases.add(Arguments.of(200, "{\"status\":\"" + status + "\"}", new GatewayInquiryResult.NotPaid(status)));
        for (String status : List.of("READY", "IN_PROGRESS", "WAITING_FOR_DEPOSIT", "NEW_STATUS"))
            cases.add(Arguments.of(200, paymentStatus(status), new GatewayInquiryResult.Unknown("status")));
        for (String body : List.of("not json", "{}", "null", "[]", "", PAYMENT + " {}"))
            cases.add(Arguments.of(200, body, new GatewayInquiryResult.Unknown("parse")));
        cases.add(Arguments.of(404, error("NOT_FOUND_PAYMENT"), new GatewayInquiryResult.NotFound()));
        for (String body : List.of(error("OTHER_ERROR"), "{}", "not json"))
            cases.add(Arguments.of(404, body, new GatewayInquiryResult.Unknown("http_404")));
        for (int status : List.of(400, 401, 403, 409, 429, 500, 502, 503, 504, 599, 201, 204, 302))
            cases.add(Arguments.of(
                    status, error("NOT_FOUND_PAYMENT"), new GatewayInquiryResult.Unknown("http_" + status)));
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("cancelCases")
    @DisplayName("취소 분류 표의 모든 응답을 마지막 취소 금액과 거절과 모름으로 구분한다")
    void classifiesCancelResponses(int status, String body, GatewayCancelResult expected) {
        // given
        respond(status, body);
        // when
        var result = gateway.cancel("request-key", CANCEL_ID, "환불");
        // then
        assertThat(result).isEqualTo(expected);
    }

    static Stream<Arguments> cancelCases() {
        List<Arguments> cases = new ArrayList<>();
        for (String status : List.of("CANCELED", "PARTIAL_CANCELED"))
            cases.add(Arguments.of(
                    200,
                    paymentStatus(status),
                    new GatewayCancelResult.Canceled("response-key", 999999999, 2000000000L)));
        for (String status : List.of("DONE", "READY", "IN_PROGRESS", "NEW_STATUS"))
            cases.add(Arguments.of(200, paymentStatus(status), new GatewayCancelResult.Unknown("status")));
        for (String body : List.of(
                "not json",
                "{}",
                "null",
                "[]",
                "",
                paymentStatus("CANCELED") + " {}",
                paymentStatus("CANCELED").replace("[{\"cancelAmount\":100},{\"cancelAmount\":999999999}]", "[]"),
                paymentStatus("CANCELED").replace("{\"cancelAmount\":999999999}", "{}")))
            cases.add(Arguments.of(200, body, new GatewayCancelResult.Unknown("parse")));
        for (String code : List.of(
                "NOT_CANCELABLE_PAYMENT",
                "NOT_CANCELABLE_AMOUNT",
                "UNAUTHORIZED_KEY",
                "INVALID_API_KEY",
                "FORBIDDEN_REQUEST",
                "INVALID_REQUEST",
                "INVALID_IDEMPOTENCY_KEY"))
            cases.add(Arguments.of(400, error(code), new GatewayCancelResult.Rejected(code)));
        for (String code : List.of("ALREADY_CANCELED_PAYMENT", "PROVIDER_ERROR"))
            cases.add(Arguments.of(400, error(code), new GatewayCancelResult.Unknown("code:" + code)));
        for (String body : List.of(
                error("NEW_ERROR"), error("REJECT_CARD_PAYMENT"), error("NOT_FOUND_PAYMENT_SESSION"), "{}", "not json"))
            cases.add(Arguments.of(400, body, new GatewayCancelResult.Unknown("code:unknown")));
        for (String code : List.of("IDEMPOTENT_REQUEST_PROCESSING", "INVALID_REQUEST", "NOT_CANCELABLE_PAYMENT"))
            cases.add(Arguments.of(409, error(code), new GatewayCancelResult.Unknown("http_409")));
        for (int status : List.of(500, 502, 503, 504, 599, 201, 204, 302))
            cases.add(
                    Arguments.of(status, error("INVALID_REQUEST"), new GatewayCancelResult.Unknown("http_" + status)));
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    @DisplayName("필수 응답 칸의 누락과 타입 오류와 정수 범위 초과는 모름이다")
    void rejectsInvalidResponseFields(String operation, String body) {
        // given
        respond(200, body);
        // when
        Object result = invoke(operation);
        // then
        assertThat(result).isEqualTo(unknown(operation, "parse"));
    }

    static Stream<Arguments> invalidFields() {
        List<Arguments> cases = new ArrayList<>();
        for (String operation : List.of("confirm", "inquiry", "cancel")) {
            String body = operation.equals("cancel") ? paymentStatus("CANCELED") : PAYMENT;
            List<String> fields = switch (operation) {
                case "confirm" -> List.of("status", "paymentKey", "orderId", "totalAmount", "approvedAt");
                case "inquiry" ->
                    List.of("status", "paymentKey", "orderId", "totalAmount", "balanceAmount", "approvedAt");
                default -> List.of("status", "paymentKey", "balanceAmount", "cancels");
            };
            var mapper = new JsonMapper();
            for (String field : fields) {
                var root = (tools.jackson.databind.node.ObjectNode) mapper.readTree(body);
                root.remove(field);
                cases.add(Arguments.of(operation, root.toString()));
                root = (tools.jackson.databind.node.ObjectNode) mapper.readTree(body);
                root.putNull(field);
                cases.add(Arguments.of(operation, root.toString()));
            }
            for (String field : operation.equals("cancel")
                    ? List.of("balanceAmount", "cancelAmount")
                    : operation.equals("confirm") ? List.of("totalAmount") : List.of("totalAmount", "balanceAmount")) {
                for (String number : List.of("1000.5", "1000.0", "\"1000\"", "9223372036854775808", "true")) {
                    String invalid = body.replaceAll("\"" + field + "\":\\d+", "\"" + field + "\":" + number);
                    cases.add(Arguments.of(operation, invalid));
                }
            }
            if (!operation.equals("cancel")) {
                cases.add(Arguments.of(operation, body.replace("2026-12-01T10:00:00+09:00", "bad-date")));
                cases.add(Arguments.of(operation, body.replace("\"response-order\"", "123")));
            }
        }
        for (String status : List.of("CANCELED", "PARTIAL_CANCELED")) {
            cases.add(Arguments.of("inquiry", paymentStatus(status).replace("3000000000", "1000.5")));
            cases.add(Arguments.of("inquiry", paymentStatus(status).replace("\"orderId\":\"response-order\",", "")));
        }
        return cases.stream();
    }

    @Test
    @DisplayName("승인 요청은 인증과 시도 멱등 키와 정수 금액을 전송한다")
    void sendsConfirmRequest() {
        // given
        Amount amount = new Amount(4000000000L);
        // when
        gateway.confirm("request-key", ORDER_ID, amount);
        // then
        CapturedRequest request = captured.get();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/v1/payments/confirm");
        assertThat(request.idempotencyKey()).isEqualTo(ORDER_ID.toString());
        assertThat(request.authorization()).isEqualTo(authorization(SECRET));
        assertThat(request.contentType()).startsWith("application/json");
        JsonNode body = new JsonMapper().readTree(request.body());
        assertThat(body.size()).isEqualTo(3);
        assertThat(body.path("paymentKey").asString()).isEqualTo("request-key");
        assertThat(body.path("orderId").asString()).isEqualTo(ORDER_ID.toString());
        assertThat(body.path("amount").isIntegralNumber()).isTrue();
        assertThat(body.path("amount").longValue()).isEqualTo(amount.value());
    }

    @Test
    @DisplayName("조회 요청은 시도 식별자 경로와 인증을 전송한다")
    void sendsInquiryRequest() {
        // given
        // when
        gateway.findByOrderId(ORDER_ID);
        // then
        assertThat(captured.get().method()).isEqualTo("GET");
        assertThat(captured.get().path()).isEqualTo("/v1/payments/orders/" + ORDER_ID);
        assertThat(captured.get().authorization()).isEqualTo(authorization(SECRET));
        assertThat(captured.get().body()).isEmpty();
    }

    @Test
    @DisplayName("취소 요청은 전달된 멱등 키와 사유만 전송하고 결제 키 경로를 인코딩한다")
    void sendsCancelRequestWithEncodedPath() {
        // given
        String paymentKey = "key/with space?한글#%";
        // when
        gateway.cancel(paymentKey, CANCEL_ID, "전액 환불");
        // then
        CapturedRequest request = captured.get();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/v1/payments/key%2Fwith%20space%3F%ED%95%9C%EA%B8%80%23%25/cancel");
        assertThat(request.idempotencyKey()).isEqualTo(CANCEL_ID.toString());
        assertThat(request.authorization()).isEqualTo(authorization(SECRET));
        JsonNode body = new JsonMapper().readTree(request.body());
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.path("cancelReason").asString()).isEqualTo("전액 환불");
        assertThat(body.has("cancelAmount")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm", "inquiry", "cancel"})
    @DisplayName("읽기 시간 초과는 모든 호출에서 모름으로 반환한다")
    void returnsUnknownOnReadTimeout(String operation) {
        // given
        delay = true;
        // when
        Object result = invoke(operation);
        // then
        assertThat(result).isEqualTo(unknown(operation, "timeout"));
        releaseResponse.countDown();
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm", "inquiry", "cancel"})
    @DisplayName("닫힌 포트의 연결 거부는 모든 호출에서 모름으로 반환한다")
    void returnsUnknownOnConnectionRefused(String operation) {
        // given
        server.stop(0);
        // when
        Object result = invoke(operation);
        // then
        assertThat(result).isEqualTo(unknown(operation, "connection"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm", "inquiry", "cancel"})
    @DisplayName("응답 도중 연결이 끊기면 모든 호출에서 모름으로 반환한다")
    void returnsUnknownOnDisconnect(String operation) {
        // given
        disconnect = true;
        // when
        Object result = invoke(operation);
        // then
        assertThat(result).isEqualTo(unknown(operation, "connection"));
    }

    @Test
    @DisplayName("비밀 키가 비어 있어도 생성되고 피지의 인증 거절을 반환한다")
    void acceptsEmptySecret() {
        // given
        gateway = new TossPaymentGateway(properties(""));
        respond(401, error("UNAUTHORIZED_KEY"));
        // when
        var result = gateway.confirm("key", ORDER_ID, new Amount(1000));
        // then
        assertThat(result).isEqualTo(new GatewayConfirmResult.Rejected("UNAUTHORIZED_KEY"));
        assertThat(captured.get().authorization()).isEqualTo(authorization(""));
    }

    @Test
    @DisplayName("설정 문자열에 비밀 키를 노출하지 않는다")
    void masksPropertiesSecret() {
        // given
        var properties = properties(SECRET);
        // when
        String value = properties.toString();
        // then
        assertThat(value).doesNotContain(SECRET).contains("[REDACTED]");
    }

    @Test
    @DisplayName("모름과 거절은 경고로 참여자 거절은 정보로 한 줄씩 기록한다")
    void logsResultsWithoutSecrets() {
        // given
        Logger logger = (Logger) LoggerFactory.getLogger(TossPaymentGateway.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            // when
            respond(400, error(SECRET));
            var confirm = gateway.confirm("key", ORDER_ID, new Amount(1000));
            var inquiry = gateway.findByOrderId(ORDER_ID);
            var cancel = gateway.cancel("key-" + SECRET, CANCEL_ID, "환불");
            respond(400, error("INVALID_REQUEST"));
            gateway.confirm("key", ORDER_ID, new Amount(1000));
            gateway.cancel("key", CANCEL_ID, "환불");
            respond(400, error("INVALID_PASSWORD"));
            gateway.confirm("key", ORDER_ID, new Amount(1000));
            // then
            assertThat(confirm).isEqualTo(new GatewayConfirmResult.Unknown("code:unknown"));
            assertThat(inquiry).isEqualTo(new GatewayInquiryResult.Unknown("http_400"));
            assertThat(cancel).isEqualTo(new GatewayCancelResult.Unknown("code:unknown"));
            assertThat(appender.list)
                    .extracting(ILoggingEvent::getLevel)
                    .containsExactly(Level.WARN, Level.WARN, Level.WARN, Level.WARN, Level.WARN, Level.INFO);
            assertThat(appender.list).allSatisfy(event -> {
                assertThat(event.getFormattedMessage())
                        .doesNotContain(SECRET, authorization(SECRET), "private-card", "\n", "\r");
                assertThat(event.getThrowableProxy()).isNull();
            });
            assertThat(appender.list.getFirst().getFormattedMessage())
                    .contains("confirm", ORDER_ID.toString(), "code:unknown");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @DisplayName("널 인자는 명시적인 인자 오류로 처리한다")
    void rejectsNullArguments() {
        // given
        Amount amount = new Amount(1000);
        // when / then
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.confirm(null, ORDER_ID, amount));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.confirm("key", null, amount));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.confirm("key", ORDER_ID, null));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.findByOrderId(null));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.cancel(null, CANCEL_ID, "환불"));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.cancel("key", null, "환불"));
        assertThatIllegalArgumentException().isThrownBy(() -> gateway.cancel("key", CANCEL_ID, null));
        assertThat(captured.get()).isNull();
    }

    private Object invoke(String operation) {
        return switch (operation) {
            case "confirm" -> gateway.confirm("key", ORDER_ID, new Amount(1000));
            case "inquiry" -> gateway.findByOrderId(ORDER_ID);
            case "cancel" -> gateway.cancel("key", CANCEL_ID, "환불");
            default -> throw new IllegalArgumentException("operation");
        };
    }

    private static Object unknown(String operation, String reason) {
        return switch (operation) {
            case "confirm" -> new GatewayConfirmResult.Unknown(reason);
            case "inquiry" -> new GatewayInquiryResult.Unknown(reason);
            case "cancel" -> new GatewayCancelResult.Unknown(reason);
            default -> throw new IllegalArgumentException("operation");
        };
    }

    private TossPaymentsProperties properties(String secret) {
        return new TossPaymentsProperties(
                "http://127.0.0.1:" + server.getAddress().getPort(),
                secret,
                Duration.ofSeconds(1),
                Duration.ofMillis(200));
    }

    private void respond(int status, String body) {
        responseStatus = status;
        responseBody = body;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            captured.set(new CapturedRequest(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getRawPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            if (delay) {
                try {
                    releaseResponse.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            if (disconnect) {
                byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length + 100L);
                exchange.getResponseBody().write(body, 0, body.length / 2);
                exchange.getResponseBody().flush();
                return;
            }
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, responseStatus == 204 || body.length == 0 ? -1 : body.length);
            if (responseStatus != 204 && body.length != 0)
                exchange.getResponseBody().write(body);
        }
    }

    private static String paymentStatus(String status) {
        return PAYMENT.replace("\"DONE\"", "\"" + status + "\"");
    }

    private static String error(String code) {
        return "{\"code\":\"" + code + "\",\"message\":\"" + SECRET + " private-card\"}";
    }

    private static String authorization(String secret) {
        return "Basic " + Base64.getEncoder().encodeToString((secret + ":").getBytes(StandardCharsets.ISO_8859_1));
    }

    private record CapturedRequest(
            String method, String path, String authorization, String idempotencyKey, String contentType, String body) {}
}
