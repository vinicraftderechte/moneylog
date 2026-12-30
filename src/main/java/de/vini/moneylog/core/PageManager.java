package de.vini.moneylog.core;

import java.util.ArrayList;
import java.util.List;

/** Zustandsautomat für die Abfrage: eine Seite anfordern, Antwort abwarten, nächste Seite. */
public final class PageManager {
    public static final int DELAY_TICKS = 30;     // Pause vor der nächsten Seite
    public static final int QUIET_TICKS = 30;     // so lange keine neue Zeile = Seite fertig
    public static final int TIMEOUT_TICKS = 200;  // 10 Sekunden ohne Antwort

    public enum State { IDLE, WAITING_TO_SEND, WAITING_FOR_REPLY, DONE }

    public enum Outcome { COMPLETE, INCOMPLETE }

    private State state = State.IDLE;
    private Outcome outcome;
    private String target;
    private String problem;
    private int page;
    private int totalPages;
    private int ticks;
    private int quiet;
    private boolean replied;
    private boolean emptyNotice;
    private boolean stale;
    private final List<Transaction> transactions = new ArrayList<>();
    private final List<String> unrecognized = new ArrayList<>();
    private final List<String> pageLines = new ArrayList<>();
    private final List<Transaction> pageEntries = new ArrayList<>();
    private final List<String> pageUnknown = new ArrayList<>();
    private List<String> previousPage = List.of();
    private int duplicateLines;
    private int maxPages;
    private int delayTicks = DELAY_TICKS;
    private String logCommand = Settings.Server.HUGOSMP.logCommand;

    public void setServer(Settings.Server server) {
        this.logCommand = server.logCommand;
    }

    /** maxPages 0 = alle Seiten. Die Pause ist nie kürzer als DELAY_TICKS. */
    public void configure(int maxPages, double delaySeconds) {
        this.maxPages = Math.max(0, maxPages);
        this.delayTicks = Math.max(DELAY_TICKS, (int) Math.round(delaySeconds * 20));
    }

    public boolean start(String player) {
        if (isRunning()) return false;
        target = player;
        state = State.WAITING_TO_SEND;
        outcome = null;
        problem = null;
        page = 1;
        totalPages = 0;
        ticks = delayTicks;
        duplicateLines = 0;
        previousPage = List.of();
        transactions.clear();
        unrecognized.clear();
        return true;
    }

    public void cancel() {
        state = State.IDLE;
    }

    /** Gibt den Befehl zurück (ohne /), der jetzt gesendet werden soll, sonst null. */
    public String tick() {
        if (state == State.WAITING_TO_SEND) {
            if (++ticks < delayTicks) return null;
            state = State.WAITING_FOR_REPLY;
            ticks = 0;
            quiet = 0;
            replied = false;
            emptyNotice = false;
            stale = false;
            pageLines.clear();
            pageEntries.clear();
            pageUnknown.clear();
            return String.format(logCommand, page, target);
        }
        if (state == State.WAITING_FOR_REPLY) {
            ticks++;
            quiet++;
            if (replied && quiet >= QUIET_TICKS) completePage();
            else if (!replied && ticks >= TIMEOUT_TICKS) {
                finish(Outcome.INCOMPLETE, "Keine Antwort auf Seite " + page);
            }
        }
        return null;
    }

    public void accept(TransactionParser.Result result) {
        if (state != State.WAITING_FOR_REPLY) return;
        switch (result.kind()) {
            case PAGE -> {
                // Antwort für eine andere Seite (verspätet) ignorieren
                stale = result.page() != page;
                if (stale) return;
                totalPages = result.totalPages();
            }
            case EMPTY -> emptyNotice = true;
            case ENTRY -> {
                if (stale) return;
                pageEntries.add(result.transaction());
                pageLines.add(result.line());
            }
            case UNRECOGNIZED -> {
                if (stale) return;
                pageUnknown.add(result.line());
                pageLines.add(result.line());
            }
            default -> {
                return;
            }
        }
        replied = true;
        quiet = 0;
    }

    private void completePage() {
        if (pageLines.isEmpty()) {
            if (emptyNotice && page == 1) finish(Outcome.COMPLETE, null);
            else if (totalPages > 0) finish(Outcome.INCOMPLETE, "Seite " + page + " kam ohne Einträge");
            else finish(Outcome.INCOMPLETE, "Seitenzahl nicht erkannt, Seite " + page + " war leer");
            return;
        }
        if (pageLines.equals(previousPage)) {
            finish(Outcome.INCOMPLETE, "Seite " + page + " ist gleich wie die Seite davor");
            return;
        }
        for (Transaction t : pageEntries) {
            if (transactions.stream().anyMatch(old -> old.line().equals(t.line()))) duplicateLines++;
        }
        transactions.addAll(pageEntries);
        unrecognized.addAll(pageUnknown);
        previousPage = List.copyOf(pageLines);

        if (totalPages > 0 && page >= totalPages) {
            finish(Outcome.COMPLETE, null);
        } else if (maxPages > 0 && page >= maxPages) {
            finish(Outcome.INCOMPLETE, "Seitenlimit: nur " + page + (totalPages > 0 ? " von " + totalPages : "") + " Seiten gelesen");
        } else {
            page++;
            state = State.WAITING_TO_SEND;
            ticks = 0;
        }
    }

    private void finish(Outcome result, String reason) {
        state = State.DONE;
        outcome = result;
        problem = reason;
    }

    public boolean isRunning() {
        return state == State.WAITING_TO_SEND || state == State.WAITING_FOR_REPLY;
    }

    public State state() { return state; }
    public Outcome outcome() { return outcome; }
    public String problem() { return problem; }
    public String target() { return target; }
    public int page() { return page; }
    public int totalPages() { return totalPages; }
    public int duplicateLines() { return duplicateLines; }
    public List<Transaction> transactions() { return List.copyOf(transactions); }
    public List<String> unrecognized() { return List.copyOf(unrecognized); }
}
