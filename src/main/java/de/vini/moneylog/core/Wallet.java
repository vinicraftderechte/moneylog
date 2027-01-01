package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Sparziel, Tageseinnahmen, Schulden und Top-Spender. Wird als JSON gespeichert. */
public class Wallet {
    public static class Day {
        public String date;
        public BigDecimal income;
        public BigDecimal goal;

        public Day(String date, BigDecimal income, BigDecimal goal) {
            this.date = date;
            this.income = income;
            this.goal = goal;
        }
    }

    public static class Debt {
        public String player;
        public BigDecimal amount;
        public String note;
        public boolean iOwe; // true = ich schulde, false = schuldet mir

        public Debt(String player, BigDecimal amount, String note, boolean iOwe) {
            this.player = player;
            this.amount = amount;
            this.note = note;
            this.iOwe = iOwe;
        }
    }

    public String date;
    public BigDecimal today = BigDecimal.ZERO;
    public BigDecimal goal = BigDecimal.ZERO;
    public boolean goalAnnounced;
    public List<Day> days = new ArrayList<>();
    public Day pending; // Abschluss, der noch nicht gezeigt wurde
    public List<Debt> debts = new ArrayList<>();
    public Map<String, BigDecimal> donors = new LinkedHashMap<>();

    /** Repariert fehlende Werte aus der Datei. */
    public Wallet fix() {
        if (today == null) today = BigDecimal.ZERO;
        if (goal == null) goal = BigDecimal.ZERO;
        if (days == null) days = new ArrayList<>();
        if (debts == null) debts = new ArrayList<>();
        if (donors == null) donors = new LinkedHashMap<>();
        return this;
    }

    /** Neuer Tag: alten Tag abschließen und bei 0 anfangen. Gibt true zurück, wenn sich etwas geändert hat. */
    public boolean rollover(LocalDate now) {
        String current = now.toString();
        if (current.equals(date)) return false;
        if (date != null && today.signum() > 0) {
            pending = new Day(date, today, goal);
            days.add(0, pending);
            while (days.size() > 30) days.remove(days.size() - 1);
        }
        date = current;
        today = BigDecimal.ZERO;
        goalAnnounced = false;
        return true;
    }

    /** Verkauf (player = null) oder Zahlung von einem Spieler. True, wenn das Ziel jetzt erreicht wurde. */
    public boolean income(String player, BigDecimal amount, LocalDate now) {
        rollover(now);
        today = today.add(amount);
        if (player != null) donors.merge(player, amount, BigDecimal::add);
        return checkGoal();
    }

    public boolean checkGoal() {
        if (goalAnnounced || goal.signum() <= 0 || today.compareTo(goal) < 0) return false;
        goalAnnounced = true;
        return true;
    }

    public void setGoal(BigDecimal value) {
        goal = value.max(BigDecimal.ZERO);
        goalAnnounced = goal.signum() > 0 && today.compareTo(goal) >= 0;
    }

    public void addDebt(String player, BigDecimal amount, String note, boolean iOwe) {
        if (amount.signum() > 0) debts.add(new Debt(player, amount, note == null ? "" : note, iOwe));
    }

    public boolean removeDebts(String player) {
        return debts.removeIf(d -> d.player.equalsIgnoreCase(player));
    }

    /**
     * Zahlung mit Schulden verrechnen: bezahlt mich jemand, sinkt "schuldet mir", bezahle ich, sinkt "ich schulde".
     * True, wenn damit alle Schulden in dieser Richtung weg sind.
     */
    public boolean settle(String player, BigDecimal amount, boolean iPaid) {
        boolean found = false;
        BigDecimal left = amount;
        for (int i = 0; i < debts.size() && left.signum() > 0; i++) {
            Debt d = debts.get(i);
            if (d.iOwe != iPaid || !d.player.equalsIgnoreCase(player)) continue;
            found = true;
            BigDecimal part = left.min(d.amount);
            d.amount = d.amount.subtract(part);
            left = left.subtract(part);
        }
        debts.removeIf(d -> d.amount.signum() <= 0);
        return found && debts.stream().noneMatch(d -> d.iOwe == iPaid && d.player.equalsIgnoreCase(player));
    }

    public List<Map.Entry<String, BigDecimal>> topDonors(int limit) {
        return donors.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(limit)
                .toList();
    }
}
