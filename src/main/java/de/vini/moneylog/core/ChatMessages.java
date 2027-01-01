package de.vini.moneylog.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Erkennt private Nachrichten: "[Nachricht] Du -> Name: Text" und "[Nachricht] Name -> Du: Text". */
public final class ChatMessages {
    public record Message(boolean sent, String player, String text) {
    }

    // Muss am Anfang stehen, sonst könnte jemand die Meldung im normalen Chat nachmachen
    private static final Pattern LINE = Pattern.compile(
            "^\\[Nachricht]\\s*(?<from>\\.?[A-Za-z0-9_]{2,16})\\s*(?:->|→|➜|➡|»)\\s*(?<to>\\.?[A-Za-z0-9_]{2,16})\\s*:\\s*(?<text>.*)$");

    public static Message parse(String raw) {
        Matcher m = LINE.matcher(TransactionParser.clean(raw));
        if (!m.matches()) return null;
        boolean fromMe = m.group("from").equalsIgnoreCase("Du");
        boolean toMe = m.group("to").equalsIgnoreCase("Du");
        if (fromMe == toMe) return null;
        return new Message(fromMe, m.group(fromMe ? "to" : "from"), m.group("text").trim());
    }

    private ChatMessages() {
    }
}
