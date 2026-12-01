package com.mogu.payment.infrastructure;

import com.mogu.payment.domain.GatewayCancelResult;
import com.mogu.payment.domain.GatewayConfirmResult;
import com.mogu.payment.domain.GatewayInquiryResult;
import java.time.OffsetDateTime;
import java.util.Set;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class TossResponseClassifier {
    private static final Set<String> DECLINED_CODES = Set.of(
            "REJECT_CARD_PAYMENT",
            "REJECT_CARD_COMPANY",
            "INVALID_CARD_EXPIRATION",
            "INVALID_STOPPED_CARD",
            "INVALID_CARD_LOST_OR_STOLEN",
            "INVALID_PASSWORD",
            "EXCEED_MAX_DAILY_PAYMENT_COUNT",
            "EXCEED_MAX_PAYMENT_AMOUNT");
    private static final Set<String> REJECTED_CODES = Set.of(
            "UNAUTHORIZED_KEY",
            "INVALID_API_KEY",
            "FORBIDDEN_REQUEST",
            "INVALID_REQUEST",
            "NOT_FOUND_PAYMENT_SESSION",
            "INVALID_IDEMPOTENCY_KEY");
    private static final Set<String> CANCEL_REJECTED_CODES = Set.of(
            "NOT_CANCELABLE_PAYMENT",
            "NOT_CANCELABLE_AMOUNT",
            "UNAUTHORIZED_KEY",
            "INVALID_API_KEY",
            "FORBIDDEN_REQUEST",
            "INVALID_REQUEST",
            "INVALID_IDEMPOTENCY_KEY");
    private static final Set<String> KNOWN_UNKNOWN_CODES = Set.of(
            "PROVIDER_ERROR", "ALREADY_PROCESSED_PAYMENT", "ALREADY_CANCELED_PAYMENT", "IDEMPOTENT_REQUEST_PROCESSING");
    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    GatewayConfirmResult confirm(int status, byte[] body) {
        if (status != 200) {
            if (!isClassifiableClientError(status)) return new GatewayConfirmResult.Unknown(httpReason(status));
            String code = errorCode(body);
            if (DECLINED_CODES.contains(code)) return new GatewayConfirmResult.Declined(code);
            if (REJECTED_CODES.contains(code)) return new GatewayConfirmResult.Rejected(code);
            return new GatewayConfirmResult.Unknown(codeReason(code));
        }
        try {
            JsonNode root = mapper.readTree(body);
            if (!text(root, "status").equals("DONE")) return new GatewayConfirmResult.Unknown("status");
            return new GatewayConfirmResult.Approved(
                    text(root, "paymentKey"),
                    text(root, "orderId"),
                    integer(root, "totalAmount"),
                    OffsetDateTime.parse(text(root, "approvedAt")));
        } catch (RuntimeException exception) {
            return new GatewayConfirmResult.Unknown("parse");
        }
    }

    GatewayInquiryResult inquiry(int status, byte[] body) {
        if (status != 200) {
            if (status == 404 && errorCode(body).equals("NOT_FOUND_PAYMENT"))
                return new GatewayInquiryResult.NotFound();
            return new GatewayInquiryResult.Unknown(httpReason(status));
        }
        try {
            JsonNode root = mapper.readTree(body);
            String paymentStatus = text(root, "status");
            return switch (paymentStatus) {
                case "DONE" ->
                    new GatewayInquiryResult.Paid(
                            text(root, "paymentKey"),
                            text(root, "orderId"),
                            integer(root, "totalAmount"),
                            integer(root, "balanceAmount"),
                            OffsetDateTime.parse(text(root, "approvedAt")));
                case "CANCELED", "PARTIAL_CANCELED" ->
                    new GatewayInquiryResult.Canceled(
                            text(root, "paymentKey"),
                            text(root, "orderId"),
                            integer(root, "totalAmount"),
                            integer(root, "balanceAmount"));
                case "ABORTED", "EXPIRED" -> new GatewayInquiryResult.NotPaid(paymentStatus);
                default -> new GatewayInquiryResult.Unknown("status");
            };
        } catch (RuntimeException exception) {
            return new GatewayInquiryResult.Unknown("parse");
        }
    }

    GatewayCancelResult cancel(int status, byte[] body) {
        if (status != 200) {
            if (!isClassifiableClientError(status)) return new GatewayCancelResult.Unknown(httpReason(status));
            String code = errorCode(body);
            if (CANCEL_REJECTED_CODES.contains(code)) return new GatewayCancelResult.Rejected(code);
            return new GatewayCancelResult.Unknown(codeReason(code));
        }
        try {
            JsonNode root = mapper.readTree(body);
            String paymentStatus = text(root, "status");
            if (!paymentStatus.equals("CANCELED") && !paymentStatus.equals("PARTIAL_CANCELED"))
                return new GatewayCancelResult.Unknown("status");
            JsonNode cancels = root.path("cancels");
            if (!cancels.isArray() || cancels.isEmpty()) throw new IllegalArgumentException("parse");
            return new GatewayCancelResult.Canceled(
                    text(root, "paymentKey"),
                    integer(cancels.get(cancels.size() - 1), "cancelAmount"),
                    integer(root, "balanceAmount"));
        } catch (RuntimeException exception) {
            return new GatewayCancelResult.Unknown("parse");
        }
    }

    private static boolean isClassifiableClientError(int status) {
        return status >= 400 && status < 500 && status != 409;
    }

    private String errorCode(byte[] body) {
        try {
            return text(mapper.readTree(body), "code");
        } catch (RuntimeException exception) {
            return "";
        }
    }

    // 알 수 없는 원격 문자열에는 비밀정보가 섞일 수 있으므로 그대로 반환하거나 기록하지 않는다.
    private static String codeReason(String code) {
        return KNOWN_UNKNOWN_CODES.contains(code) ? "code:" + code : "code:unknown";
    }

    private static String httpReason(int status) {
        return "http_" + status;
    }

    private static String text(JsonNode root, String field) {
        JsonNode value = root.path(field);
        if (!value.isString() || value.asString().isBlank()) throw new IllegalArgumentException("parse");
        return value.asString();
    }

    private static long integer(JsonNode root, String field) {
        JsonNode value = root.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) throw new IllegalArgumentException("parse");
        return value.longValue();
    }
}
