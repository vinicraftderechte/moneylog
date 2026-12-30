package de.vini.moneylog.core;

import java.util.ArrayList;
import java.util.List;

/** Zerlegt eine Chatnachricht in Zeilen und bestimmt für jede die Farbe des Betrags. */
public final class ChatLines {
    /** rgb darf null sein (keine Farbe gesetzt). */
    public record Segment(String text, Integer rgb) {
    }

    public record Line(String text, TransactionParser.Color color) {
    }

    public static List<Line> split(List<Segment> segments) {
        List<Line> lines = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        List<Integer> colors = new ArrayList<>();
        for (Segment segment : segments) {
            Integer rgb = segment.rgb();
            String s = segment.text();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '§' && i + 1 < s.length()) {   // alte Farbcodes
                    rgb = legacy(s.charAt(++i), rgb, segment.rgb());
                } else if (c == '\n') {
                    lines.add(line(text, colors));
                    text.setLength(0);
                    colors.clear();
                } else {
                    text.append(c);
                    colors.add(rgb);
                }
            }
        }
        lines.add(line(text, colors));
        return lines;
    }

    private static Integer legacy(char code, Integer current, Integer base) {
        return switch (Character.toLowerCase(code)) {
            case 'a' -> 0x55FF55;
            case '2' -> 0x00AA00;
            case 'c' -> 0xFF5555;
            case '4' -> 0xAA0000;
            case 'r' -> base;
            case 'k', 'l', 'm', 'n', 'o' -> current;
            default -> 0xFFFFFF;
        };
    }

    /** Farbe der ersten Ziffer nach dem letzten $-Zeichen. */
    private static Line line(StringBuilder text, List<Integer> colors) {
        int i = text.lastIndexOf("$");
        TransactionParser.Color color = TransactionParser.Color.NONE;
        while (i >= 0 && ++i < text.length()) {
            if (Character.isDigit(text.charAt(i))) {
                color = classify(colors.get(i));
                break;
            }
        }
        return new Line(text.toString(), color);
    }

    static TransactionParser.Color classify(Integer rgb) {
        if (rgb == null) return TransactionParser.Color.NONE;
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        if (g > 100 && g > r * 1.3 && g > b * 1.3) return TransactionParser.Color.GREEN;
        if (r > 100 && r > g * 1.7 && r > b * 1.7) return TransactionParser.Color.RED;
        return TransactionParser.Color.NONE;
    }

    private ChatLines() {
    }
}
