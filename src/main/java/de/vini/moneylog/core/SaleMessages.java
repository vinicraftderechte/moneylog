package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Erkennt die Verkaufs-Meldung: "[HugoSMP] +$1.296 (Basis: $810, Bonus: ...)". */
public final class SaleMessages {
    // Am Anfang verankert, damit niemand die Meldung im normalen Chat nachmachen kann
    private static final Pattern LINE = Pattern.compile(
            "^\\[HugoSMP]\\s*\\+\\s?\\$\\s?(?<number>\\d+(?:[.,]\\d+)*)\\s?(?<suffix>(?i:mio|mrd|k|m|b))?(?:\\s*\\(Basis:.*)?$");

    /** Gesamtbetrag (Bonus schon enthalten) oder null. */
    public static BigDecimal parse(String raw) {
        Matcher m = LINE.matcher(TransactionParser.clean(raw));
        return m.matches() ? TransactionParser.toNumber(m.group("number"), m.group("suffix")) : null;
    }

    private SaleMessages() {
    }
}
