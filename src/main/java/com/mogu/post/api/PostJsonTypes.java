package com.mogu.post.api;

import com.mogu.post.domain.FoodCategory;
import com.mogu.post.domain.JoinMode;
import com.mogu.post.domain.PlaceType;
import com.mogu.post.domain.PostType;
import com.mogu.post.domain.ProductCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** 요청 필드에만 적용해 숫자 문자열이나 소수를 정수로 자동 변환하지 않는다. */
public final class PostJsonTypes {
    private PostJsonTypes() {}

    public static final class IntegerValue extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Integer.class, "정수를 입력해 주세요.");
            return parser.getIntValue();
        }
    }

    public static final class LongValue extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Long.class, "정수를 입력해 주세요.");
            return parser.getLongValue();
        }
    }

    public static final class DecimalValue extends ValueDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT) && !parser.hasToken(JsonToken.VALUE_NUMBER_FLOAT))
                return context.reportInputMismatch(BigDecimal.class, "숫자를 입력해 주세요.");
            return parser.getDecimalValue();
        }
    }

    public static final class InstantValue extends ValueDeserializer<Instant> {
        @Override
        public Instant deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING))
                return context.reportInputMismatch(Instant.class, "시각 문자열을 입력해 주세요.");
            try {
                return Instant.parse(parser.getString());
            } catch (DateTimeParseException ex) {
                return context.reportInputMismatch(Instant.class, "올바른 시각 문자열을 입력해 주세요.");
            }
        }
    }

    public static final class TextValue extends ValueDeserializer<String> {
        @Override
        public String getNullValue(DeserializationContext context) {
            return context.reportInputMismatch(String.class, "문자열에 null을 보낼 수 없습니다.");
        }

        @Override
        public String getAbsentValue(DeserializationContext context) {
            return null;
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING))
                return context.reportInputMismatch(String.class, "문자열을 입력해 주세요.");
            return parser.getString();
        }
    }

    public abstract static class EnumValue<T extends Enum<T>> extends ValueDeserializer<T> {
        private final Class<T> type;

        protected EnumValue(Class<T> type) {
            this.type = type;
        }

        @Override
        public T deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) return context.reportInputMismatch(type, "허용된 문자열을 입력해 주세요.");
            try {
                return Enum.valueOf(type, parser.getString());
            } catch (IllegalArgumentException ex) {
                return context.reportInputMismatch(type, "허용된 문자열을 입력해 주세요.");
            }
        }

        @Override
        public T getNullValue(DeserializationContext context) {
            return context.reportInputMismatch(type, "null을 보낼 수 없습니다.");
        }

        @Override
        public T getAbsentValue(DeserializationContext context) {
            return null;
        }
    }

    public static final class PostTypeValue extends EnumValue<PostType> {
        public PostTypeValue() {
            super(PostType.class);
        }
    }

    public static final class JoinModeValue extends EnumValue<JoinMode> {
        public JoinModeValue() {
            super(JoinMode.class);
        }
    }

    public static final class ProductCategoryValue extends EnumValue<ProductCategory> {
        public ProductCategoryValue() {
            super(ProductCategory.class);
        }
    }

    public static final class FoodCategoryValue extends EnumValue<FoodCategory> {
        public FoodCategoryValue() {
            super(FoodCategory.class);
        }
    }

    public static final class PlaceTypeValue extends EnumValue<PlaceType> {
        public PlaceTypeValue() {
            super(PlaceType.class);
        }
    }
}
