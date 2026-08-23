package io.github.ydmq.broadenedae.core.crafting;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.OptionalLong;

import appeng.client.gui.MathExpressionParser;

public final class LongCraftAmountValueSupport {
    private LongCraftAmountValueSupport() {
    }

    public static OptionalLong parseExternalAmount(String rawText, DecimalFormat decimalFormat, int amountPerUnit,
            long minValue, long maxValue) {
        if (decimalFormat == null || amountPerUnit <= 0) {
            return OptionalLong.empty();
        }

        String valueText = rawText == null ? "" : rawText;
        if (valueText.startsWith("=")) {
            valueText = valueText.substring(1);
        }

        var parsed = MathExpressionParser.parse(valueText, decimalFormat);
        if (parsed.isEmpty()) {
            return OptionalLong.empty();
        }

        var value = parsed.get();
        if (amountPerUnit == 1 && value.scale() > 0) {
            return OptionalLong.empty();
        }

        var externalValue = value.multiply(BigDecimal.valueOf(amountPerUnit), MathContext.DECIMAL128)
                .setScale(0, RoundingMode.UP);
        if (externalValue.compareTo(BigDecimal.valueOf(minValue)) < 0
                || externalValue.compareTo(BigDecimal.valueOf(maxValue)) > 0) {
            return OptionalLong.empty();
        }

        try {
            return OptionalLong.of(externalValue.longValueExact());
        } catch (ArithmeticException ignored) {
            return OptionalLong.empty();
        }
    }
}
