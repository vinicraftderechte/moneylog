package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Erkennt die Meldung, die direkt beim Bezahlen oder Bekommen im Chat erscheint. */
public final class PayMessages {
    public record Payment(Direction direction, String player, BigDecimal amount) {
    }

    private record Rule(Pattern pattern, Direction direction) {
    }

    private static final String PREFIX = "^(?:\\[[^\\]]{1,24}]\\s*|[»>✉$]\\s*)?";
    private static final String NAME = "(?<name>\\.?[A-Za-z0-9_]{3,16})";
    private static final String AMOUNT = "\\$\\s?(?<number>\\d+(?:[.,]\\d+)*)\\s?(?<suffix>(?i:mio|mrd|k|m|b))?";
    private static final String PAID = "(?:gezahlt|bezahlt|gesendet|geschickt|überwiesen|gegeben|gepayt)[.!]?$";

    private static final List<Rule> RULES = List.of(
            rule(NAME + " hat dir " + AMOUNT + " " + PAID, Direction.RECEIVED),
            rule("du hast " + AMOUNT + " von " + NAME + " (?:erhalten|bekommen)[.!]?$", Direction.RECEIVED),
            rule("du hast von " + NAME + " " + AMOUNT + " (?:erhalten|bekommen)[.!]?$", Direction.RECEIVED),
            rule("du hast " + NAME + " " + AMOUNT + " " + PAID, Direction.SENT),
            rule("du hast " + AMOUNT + " an " + NAME + " " + PAID, Direction.SENT));

    private static Rule rule(String body, Direction direction) {
        return new Rule(Pattern.compile(PREFIX + body, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), direction);
    }

    public static Payment parse(String raw) {
        String line = TransactionParser.clean(raw);
        for (Rule rule : RULES) {
            Matcher m = rule.pattern().matcher(line);
            if (!m.find()) continue;
            BigDecimal amount = TransactionParser.toNumber(m.group("number"), m.group("suffix"));
            return amount == null ? null : new Payment(rule.direction(), m.group("name"), amount);
        }
        return null;
    }

    private PayMessages() {
    }
}
