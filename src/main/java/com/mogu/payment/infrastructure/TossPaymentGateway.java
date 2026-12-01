package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.Amount;
import com.mogu.payment.domain.GatewayCancelResult;
import com.mogu.payment.domain.GatewayConfirmResult;
import com.mogu.payment.domain.GatewayInquiryResult;
import com.mogu.payment.domain.PaymentAttemptId;
import com.mogu.payment.domain.PaymentGateway;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.DefaultUriBuilderFactory;

public final class TossPaymentGateway implements PaymentGateway {
    private static final Logger log = LoggerFactory.getLogger(TossPaymentGateway.class);
    private final RestClient client;
    private final TossResponseClassifier classifier = new TossResponseClassifier();
    private final String secretKey;

    public TossPaymentGateway(TossPaymentsProperties properties) {
        secretKey = properties.secretKey() == null ? "" : properties.secretKey();
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        var uriFactory = new DefaultUriBuilderFactory(properties.baseUrl());
        uriFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.TEMPLATE_AND_VALUES);
        client = RestClient.builder()
                .uriBuilderFactory(uriFactory)
                .requestFactory(factory)
                .defaultHeaders(headers -> headers.setBasicAuth(secretKey, ""))
                .build();
    }

    @Override
    public GatewayConfirmResult confirm(String paymentKey, PaymentAttemptId orderId, Amount amount) {
        require(paymentKey, orderId, amount);
        var result = execute(
                () -> client.post()
                        .uri("/v1/payments/confirm")
                        .header("Idempotency-Key", orderId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("paymentKey", paymentKey, "orderId", orderId.toString(), "amount", amount.value()))
                        .exchange((request, response) -> classifier.confirm(
                                response.getStatusCode().value(),
                                response.getBody().readAllBytes())),
                GatewayConfirmResult.Unknown::new);
        switch (result) {
            case GatewayConfirmResult.Unknown unknown -> warn("confirm", orderId.toString(), unknown.reason());
            case GatewayConfirmResult.Rejected rejected -> warn("confirm", orderId.toString(), rejected.code());
            case GatewayConfirmResult.Declined declined ->
                log.info("toss operation=confirm id={} code={}", orderId, declined.code());
            default -> {}
        }
        return result;
    }

    @Override
    public GatewayInquiryResult findByOrderId(PaymentAttemptId orderId) {
        require(orderId);
        var result = execute(
                () -> client.get()
                        .uri("/v1/payments/orders/{orderId}", orderId.toString())
                        .exchange((request, response) -> classifier.inquiry(
                                response.getStatusCode().value(),
                                response.getBody().readAllBytes())),
                GatewayInquiryResult.Unknown::new);
        if (result instanceof GatewayInquiryResult.Unknown unknown)
            warn("inquiry", orderId.toString(), unknown.reason());
        return result;
    }

    @Override
    public GatewayCancelResult cancel(String paymentKey, UUID idempotencyKey, String cancelReason) {
        require(paymentKey, idempotencyKey, cancelReason);
        var result = execute(
                () -> client.post()
                        .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                        .header("Idempotency-Key", idempotencyKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("cancelReason", cancelReason))
                        .exchange((request, response) -> classifier.cancel(
                                response.getStatusCode().value(),
                                response.getBody().readAllBytes())),
                GatewayCancelResult.Unknown::new);
        switch (result) {
            case GatewayCancelResult.Unknown unknown -> warn("cancel", paymentKey, unknown.reason());
            case GatewayCancelResult.Rejected rejected -> warn("cancel", paymentKey, rejected.code());
            default -> {}
        }
        return result;
    }

    private <T> T execute(GatewayCall<T> call, Function<String, T> unknown) {
        try {
            return call.invoke();
        } catch (RuntimeException exception) {
            return unknown.apply(transportReason(exception));
        }
    }

    private static String transportReason(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) return "timeout";
        }
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) return "connection";
        }
        return "client";
    }

    private void warn(String operation, String id, String reason) {
        String safeId = secretKey.isEmpty() ? id : id.replace(secretKey, "[REDACTED]");
        log.warn(
                "toss operation={} id={} reason={}",
                operation,
                safeId.replace('\n', '_').replace('\r', '_'),
                reason);
    }

    private static void require(Object... values) {
        for (Object value : values) {
            if (value == null) throw new IllegalArgumentException("gateway arguments are required");
        }
    }

    @FunctionalInterface
    private interface GatewayCall<T> {
        T invoke();
    }
}
