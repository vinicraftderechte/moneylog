package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest eine Chatzeile. Das echte HugoSMP-Format ist noch nicht bestätigt:
 * Alles, was nicht eindeutig ist, wird NICHT mitgerechnet.
 */
public final class TransactionParser {
    public enum Color { NONE, GREEN, RED }

    public enum Kind { OTHER, ENTRY, UNRECOGNIZED, PAGE, EMPTY }

    public record Result(Kind kind, Transaction transaction, int page, int totalPages, String line) {
    }

    private static final Pattern DATE = Pattern.compile("(?<![\\d.,])\\d{1,2}\\.\\d{1,2}\\.(?:\\d{2,4})?(?![\\d])|\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TIME = Pattern.compile("(?<![\\d])\\d{1,2}:\\d{2}(?::\\d{2})?(?![\\d])");
    private static final Pattern PAGE = Pattern.compile(
            "(?i)(?:seite|page)\\s*:?\\s*(\\d+)\\s*(?:/|von|of)\\s*(\\d+)|\\((\\d+)\\s*/\\s*(\\d+)\\)");
    private static final Pattern EMPTY = Pattern.compile("(?i)keine\\s+(?:\\p{L}+\\s+)?(?:transaktionen|einträge|buchungen)|no\\s+(?:transactions|entries)");
    private static final String NUMBER = "(\\d+(?:[.,]\\d+)*)(?:\\s?((?i:mio|mrd|k|m|b))(?![\\p{L}\\d]))?";
    // Betrag mit $ (davor oder dahinter) oder mit Vorzeichen
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\p{L}\\d_.,])(?:([+\\-−])\\s?)?(?:\\$\\s?" + NUMBER + "|" + NUMBER + "\\s?\\$)"
                    + "|\\$\\s?([+\\-−])\\s?" + NUMBER
                    + "|(?<![\\p{L}\\d_.,])([+\\-−])" + NUMBER + "(?![\\p{L}\\d_])");

    // Echtes HugoSMP-Format: [30.12.26] (17:12) Name » Name - $35.751.256
    // Der Strich ist nur ein Trenner. Die Richtung steht allein in der Farbe des Betrags.
    private static final Pattern LOG_LINE = Pattern.compile(
            "^\\[(\\d{1,2}\\.\\d{1,2}\\.\\d{2,4})]\\s*\\((\\d{1,2}:\\d{2}(?::\\d{2})?)\\)\\s*"
                    + "(\\.?\\w+)\\s*[^\\w\\s$]{1,3}\\s*(\\.?\\w+)\\s*[-–—−:|]\\s*[+\\-−]?\\s*\\$\\s*" + NUMBER + "$");

    public static String clean(String text) {
        return text.replaceAll("§.", "").trim();
    }

    public static Result parse(String raw, Color color, String target) {
        String line = clean(raw);
        Matcher log = LOG_LINE.matcher(line);
        if (log.matches()) return logLine(log, color, target, line);
        // Spielerchat und eigene Meldungen nie auswerten
        if (line.isEmpty() || line.startsWith("<") || line.startsWith("[BrokeFriends]")
                || line.contains("»") || line.contains("[Nachricht]")) {
            return result(Kind.OTHER, line);
        }
        if (EMPTY.matcher(line).find()) return result(Kind.EMPTY, line);

        String date = first(DATE, line);
        String time = first(TIME, line);
        String rest = TIME.matcher(DATE.matcher(line).replaceAll(" ")).replaceAll(" ");

        Pattern name = Pattern.compile("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(target) + "(?![A-Za-z0-9_])");
        boolean mentionsTarget = name.matcher(rest).find();
        rest = name.matcher(rest).replaceAll(" \u0001 ");

        Matcher page = PAGE.matcher(rest);
        if (page.find() && !rest.contains("$")) {
            String current = page.group(1) != null ? page.group(1) : page.group(3);
            String total = page.group(2) != null ? page.group(2) : page.group(4);
            try {
                return new Result(Kind.PAGE, null, Integer.parseInt(current), Integer.parseInt(total), line);
            } catch (NumberFormatException e) {
                return result(Kind.OTHER, line);
            }
        }

        Matcher amount = AMOUNT.matcher(rest);
        if (!amount.find()) return result(Kind.OTHER, line);
        String sign = firstGroup(amount, 1, 6, 9);
        String number = firstGroup(amount, 2, 4, 7, 10);
        String suffix = firstGroup(amount, 3, 5, 8, 11);
        boolean severalAmounts = amount.find();

        String lower = rest.toLowerCase(Locale.ROOT);
        boolean stamped = date != null || time != null;
        // Live-Meldung einer neuen Zahlung (ohne Zeitstempel) gehört nicht zum Log
        if (!stamped && (lower.contains("hat dir") || lower.contains("du hast"))) return result(Kind.OTHER, line);
        if (!mentionsTarget) return stamped ? result(Kind.UNRECOGNIZED, line) : result(Kind.OTHER, line);

        BigDecimal value = toNumber(number, suffix);
        EnumSet<Direction> directions = directions(lower, sign, color);
        if (severalAmounts || value == null || directions.size() != 1) return result(Kind.UNRECOGNIZED, line);
        Transaction t = new Transaction(date, time, directions.iterator().next(), value, line);
        return new Result(Kind.ENTRY, t, 0, 0, line);
    }

    private static Result logLine(Matcher log, Color color, String target, String line) {
        boolean mentioned = log.group(3).equalsIgnoreCase(target) || log.group(4).equalsIgnoreCase(target);
        BigDecimal value = toNumber(log.group(5), log.group(6));
        if (!mentioned || value == null || color == Color.NONE) return result(Kind.UNRECOGNIZED, line);
        Direction direction = color == Color.GREEN ? Direction.RECEIVED : Direction.SENT;
        return new Result(Kind.ENTRY, new Transaction(log.group(1), log.group(2), direction, value, line), 0, 0, line);
    }

    /** Sammelt alle Hinweise auf die Richtung. Widersprechen sie sich, zählt die Zeile nicht. */
    private static EnumSet<Direction> directions(String text, String sign, Color color) {
        EnumSet<Direction> found = EnumSet.noneOf(Direction.class);
        if (sign != null) found.add(sign.equals("+") ? Direction.RECEIVED : Direction.SENT);
        if (color == Color.GREEN) found.add(Direction.RECEIVED);
        if (color == Color.RED) found.add(Direction.SENT);
        if (has(text, "(von|from)\\s*:?\\s*\u0001") || has(text, "hat dir") || has(text, "erhalten|bekommen|received")) {
            found.add(Direction.RECEIVED);
        }
        boolean iPaid = !text.contains("hat dir") && has(text, "gesendet|gezahlt|bezahlt|überwiesen|sent|paid");
        if (has(text, "(an|to)\\s*:?\\s*\u0001") || (iPaid && !has(text, "von|from|erhalten|bekommen"))) {
            found.add(Direction.SENT);
        }
        return found;
    }

    private static boolean has(String text, String regex) {
        return Pattern.compile("(?<![\\p{L}\\d_])(?:" + regex + ")(?![\\p{L}\\d_])").matcher(text).find();
    }

    /** 13.440, 1,234.50, 1.234,50, 5k, 1,5 Mio. Gibt null bei ungültiger Schreibweise zurück. */
    static BigDecimal toNumber(String number, String suffix) {
        int dot = number.lastIndexOf('.');
        int comma = number.lastIndexOf(',');
        String plain;
        boolean grouped = number.matches("\\d{1,3}(\\.\\d{3})+") || number.matches("\\d{1,3}(,\\d{3})+");
        if (dot < 0 && comma < 0) {
            plain = number;
        } else if (grouped && (suffix == null || number.split("[.,]").length > 2)) {
            plain = number.replaceAll("[.,]", "");
        } else {
            int last = Math.max(dot, comma);
            String whole = number.substring(0, last);
            String fraction = number.substring(last + 1);
            char thousands = number.charAt(last) == '.' ? ',' : '.';
            boolean wholeOk = whole.matches("\\d+") || whole.matches("\\d{1,3}(" + Pattern.quote("" + thousands) + "\\d{3})+");
            if (!wholeOk || fraction.length() > 2) return null;
            plain = whole.replaceAll("[.,]", "") + "." + fraction;
        }
        BigDecimal value = new BigDecimal(plain);
        if (suffix == null) return value;
        return value.movePointRight(switch (suffix.toLowerCase(Locale.ROOT)) {
            case "k" -> 3;
            case "m", "mio" -> 6;
            default -> 9;
        });
    }

    private static String first(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group() : null;
    }

    private static String firstGroup(Matcher m, int... groups) {
        for (int g : groups) {
            if (m.group(g) != null) return m.group(g);
        }
        return null;
    }

    private static Result result(Kind kind, String line) {
        return new Result(kind, null, 0, 0, line);
    }

    private TransactionParser() {
    }
}
