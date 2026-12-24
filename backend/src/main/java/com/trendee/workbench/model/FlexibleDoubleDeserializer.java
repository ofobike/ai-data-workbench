package com.trendee.workbench.model;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import java.io.IOException;

/** Accepts JSON numbers, numeric strings, blank strings and null for nullable Double fields. */
public class FlexibleDoubleDeserializer extends JsonDeserializer<Double> {

    /** 兼容 number / 数字字符串 / 空字符串 / null，种子中的 reported_mention_rate 存在 "" 值。 */
    @Override
    public Double deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonToken token = parser.currentToken();
        if (token == JsonToken.VALUE_NULL) {
            return null;
        }
        if (token == JsonToken.VALUE_NUMBER_INT || token == JsonToken.VALUE_NUMBER_FLOAT) {
            return parser.getDoubleValue();
        }
        if (token == JsonToken.VALUE_STRING) {
            String text = parser.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ex) {
                throw InvalidFormatException.from(parser, "not a numeric value: " + text, text, Double.class);
            }
        }
        return (Double) context.handleUnexpectedToken(Double.class, parser);
    }
}
