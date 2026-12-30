package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Money {
    private static final Pattern INPUT = Pattern.compile("(?i)\\$?(\\d+(?:[.,]\\d+)*)(mio|mrd|k|m|b)?\\$?");

    public static String format(BigDecimal value, boolean shortForm) {
        String sign = value.signum() < 0 ? "-" : "";
        BigDecimal v = value.abs();
        String unit = "";
        if (shortForm) {
            if (v.compareTo(BigDecimal.ONE.movePointRight(9)) >= 0) { v = v.movePointLeft(9); unit = " Mrd"; }
            else if (v.compareTo(BigDecimal.ONE.movePointRight(6)) >= 0) { v = v.movePointLeft(6); unit = " Mio"; }
        }
        DecimalFormat format = new DecimalFormat(unit.isEmpty() ? "#,##0.##" : "#,##0.#",
                DecimalFormatSymbols.getInstance(Locale.GERMANY));
        format.setRoundingMode(RoundingMode.DOWN);
        return sign + "$" + format.format(v) + unit;
    }

    /** Eingabe für den Testbefehl: 3, 93.367.202, 1m, 1,5mio, 1b. null = ungültig. */
    public static BigDecimal parse(String text) {
        Matcher m = INPUT.matcher(text);
        return m.matches() ? TransactionParser.toNumber(m.group(1), m.group(2)) : null;
    }

    private Money() {
    }
}
