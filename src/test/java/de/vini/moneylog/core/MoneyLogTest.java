package de.vini.moneylog.core;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static de.vini.moneylog.core.TransactionParser.Color.GREEN;
import static de.vini.moneylog.core.TransactionParser.Color.NONE;
import static de.vini.moneylog.core.TransactionParser.Color.RED;
import static org.junit.jupiter.api.Assertions.*;

/** Die Testzeilen sind erfunden. Sie beweisen die Logik, NICHT das echte HugoSMP-Format. */
class MoneyLogTest {
    private final PageManager pages = new PageManager();
    private final List<String> sent = new ArrayList<>();

    private void ticks(int n) {
        for (int i = 0; i < n; i++) {
            String command = pages.tick();
            if (command != null) sent.add(command);
        }
    }

    private void reply(String... lines) {
        for (String line : lines) pages.accept(TransactionParser.parse(line, NONE, "Steve"));
    }

    private void page(String... lines) {
        ticks(PageManager.DELAY_TICKS);
        reply(lines);
        ticks(PageManager.QUIET_TICKS);
    }

    private static TransactionParser.Result parse(String line) {
        return TransactionParser.parse(line, NONE, "Steve");
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "war " + actual);
    }

    /** Format nach echtem HugoSMP-Screenshot. */
    @Test
    void realHugoFormat() {
        String line = "[30.12.26] (17:12) ViniMiner2 » ViniMiner - $35.751.256";
        Transaction in = TransactionParser.parse(line, GREEN, "ViniMiner").transaction();
        assertEquals(Direction.RECEIVED, in.direction());
        assertMoney("35751256", in.amount());
        assertEquals(Direction.SENT, TransactionParser.parse(line, RED, "ViniMiner").transaction().direction());
        assertEquals(TransactionParser.Kind.UNRECOGNIZED, TransactionParser.parse(line, NONE, "ViniMiner").kind());
    }

    @Test
    void colorPerLine() {
        List<ChatLines.Line> lines = ChatLines.split(List.of(
                new ChatLines.Segment("[x] - ", null), new ChatLines.Segment("$2", 0xFF5555),
                new ChatLines.Segment("\n[y] - ", null), new ChatLines.Segment("$8.000", 0x55FF55),
                new ChatLines.Segment("\n[z] - §a$620", null)));
        assertEquals(RED, lines.get(0).color());
        assertEquals(GREEN, lines.get(1).color());
        assertEquals(GREEN, lines.get(2).color());
    }

    @Test
    void onePage() {
        pages.start("Steve");
        page("Seite 1/1", "30.12. 10:00 Steve +$500");
        assertEquals(PageManager.Outcome.COMPLETE, pages.outcome());
        assertEquals(List.of("money log 1 Steve"), sent);
        assertEquals(1, pages.transactions().size());
    }

    @Test
    void secondPageIsRequested() {
        pages.start("Steve");
        page("Seite 1/2", "30.12. 10:00 Steve +$500");
        page("Seite 2/2", "29.12. 10:00 Steve -$200");
        assertEquals(List.of("money log 1 Steve", "money log 2 Steve"), sent);
        assertEquals(PageManager.Outcome.COMPLETE, pages.outcome());
        assertMoney("300", MoneyCalculator.calculate(pages.transactions()).net());
    }

    @Test
    void moreThanTenPages() {
        pages.start("Steve");
        for (int i = 1; i <= 12; i++) page("Seite " + i + "/12", i + ".12. 10:00 Steve +$1");
        assertEquals(12, sent.size());
        assertEquals("money log 12 Steve", sent.get(11));
        assertEquals(PageManager.Outcome.COMPLETE, pages.outcome());
        assertEquals(12, pages.transactions().size());
    }

    @Test
    void emptyLog() {
        pages.start("Steve");
        page("Keine Transaktionen gefunden.");
        assertEquals(PageManager.Outcome.COMPLETE, pages.outcome());
        assertTrue(pages.transactions().isEmpty());
    }

    @Test
    void noAnswerTimesOut() {
        pages.start("Steve");
        ticks(PageManager.DELAY_TICKS + PageManager.TIMEOUT_TICKS);
        assertEquals(PageManager.Outcome.INCOMPLETE, pages.outcome());
        assertEquals(1, sent.size());
    }

    @Test
    void lateAnswerIsIgnored() {
        pages.start("Steve");
        page("Seite 1/2", "30.12. 10:00 Steve +$5");
        ticks(PageManager.DELAY_TICKS);
        reply("Seite 1/2", "30.12. 10:00 Steve +$5", "Seite 2/2", "29.12. 10:00 Steve +$7");
        ticks(PageManager.QUIET_TICKS);
        assertMoney("12", MoneyCalculator.calculate(pages.transactions()).received());
    }

    @Test
    void repeatedPageIsNotCountedTwice() {
        pages.start("Steve");
        page("30.12. 10:00 Steve +$5");
        page("30.12. 10:00 Steve +$5");
        assertEquals(1, pages.transactions().size());
        assertEquals(PageManager.Outcome.INCOMPLETE, pages.outcome());
    }

    @Test
    void unknownPageInfoStillLoadsPageTwoButIsIncomplete() {
        pages.start("Steve");
        page("30.12. 10:00 Steve +$5");
        page("29.12. 10:00 Steve +$6");
        ticks(PageManager.DELAY_TICKS + PageManager.TIMEOUT_TICKS);
        assertEquals("money log 2 Steve", sent.get(1));
        assertEquals(PageManager.Outcome.INCOMPLETE, pages.outcome());
        assertEquals(2, pages.transactions().size());
    }

    @Test
    void noParallelQueries() {
        assertTrue(pages.start("Steve"));
        assertFalse(pages.start("Alex"));
    }

    @Test
    void invalidAmount() {
        assertEquals(TransactionParser.Kind.UNRECOGNIZED, parse("30.12. Steve +$1.2.3").kind());
    }

    @Test
    void amountFormats() {
        assertMoney("13440", parse("30.12. Steve +$13.440").transaction().amount());
        assertMoney("1234.5", parse("30.12. Steve +$1,234.50").transaction().amount());
        assertMoney("1234.5", parse("30.12. Steve +1.234,50$").transaction().amount());
        assertMoney("5000", parse("30.12. Steve +$5k").transaction().amount());
        assertMoney("1500000", parse("30.12. Steve +$1,5 Mio").transaction().amount());
    }

    @Test
    void wrongPlayerIsNotCounted() {
        assertEquals(TransactionParser.Kind.UNRECOGNIZED, parse("30.12. 10:00 Steve2 +$5").kind());
        assertEquals(TransactionParser.Kind.OTHER, parse("<Alex> Steve +$5").kind());
        assertEquals(TransactionParser.Kind.OTHER, parse("Steve hat dir $5 gezahlt.").kind());
    }

    @Test
    void direction() {
        assertEquals(Direction.RECEIVED, parse("30.12. $5 von Steve").transaction().direction());
        assertEquals(Direction.SENT, parse("30.12. $5 an Steve").transaction().direction());
        assertEquals(Direction.RECEIVED, TransactionParser.parse("30.12. Steve $5", GREEN, "Steve").transaction().direction());
        assertEquals(Direction.SENT, TransactionParser.parse("30.12. Steve $5", RED, "Steve").transaction().direction());
        assertEquals(TransactionParser.Kind.UNRECOGNIZED, parse("30.12. Steve $5").kind());
        assertEquals(TransactionParser.Kind.UNRECOGNIZED, TransactionParser.parse("30.12. Steve +$5", RED, "Steve").kind());
    }

    @Test
    void largeAmountsStayExact() {
        pages.start("Steve");
        page("Seite 1/1", "30.12. 10:00 Steve +$999999999999999999,99", "30.12. 10:01 Steve -$0,01");
        assertMoney("999999999999999999.98", MoneyCalculator.calculate(pages.transactions()).net());
    }

    @Test
    void pageLimitStopsAndSaysSo() {
        pages.configure(2, 1.5);
        pages.start("Steve");
        page("Seite 1/5", "30.12. 10:00 Steve +$1");
        page("Seite 2/5", "29.12. 10:00 Steve +$1");
        ticks(PageManager.DELAY_TICKS * 3);
        assertEquals(2, sent.size());
        assertEquals(PageManager.Outcome.INCOMPLETE, pages.outcome());
    }

    @Test
    void animationTiers() {
        Settings settings = new Settings();
        assertEquals(0, settings.tier(new BigDecimal("999999")));
        assertEquals(1, settings.tier(new BigDecimal("1000000")));
        assertEquals(5, settings.tier(new BigDecimal("100000000")));
        assertEquals(7, settings.tier(new BigDecimal("1000000000")));
        assertEquals(10, settings.tier(new BigDecimal("100000000000")));
    }

    @Test
    void livePayMessages() {
        PayMessages.Payment in = PayMessages.parse("KaiDerBauer hat dir $20.000 gezahlt.");
        assertEquals(Direction.RECEIVED, in.direction());
        assertEquals("KaiDerBauer", in.player());
        assertMoney("20000", in.amount());
        PayMessages.Payment out = PayMessages.parse("[HugoSMP] Du hast Steve $1,5M gezahlt.");
        assertEquals(Direction.SENT, PayMessages.parse("[HugoSMP] Du hast $2 an ViniMiner2 gezahlt.").direction());
        assertEquals(Direction.RECEIVED, PayMessages.parse("[HugoSMP] Du hast $1 von ViniMiner2 erhalten.").direction());
        assertEquals(Direction.SENT, out.direction());
        assertMoney("1500000", out.amount());
        assertEquals("Alex", PayMessages.parse("Du hast $5 an Alex gesendet!").player());
        assertEquals(null, PayMessages.parse("Steve » du hast Alex $5 gezahlt"));
        assertEquals(null, PayMessages.parse("[HugoSMP] +$13.440 (Basis: $11.200)"));
    }

    @Test
    void moneyTextAndTestInput() {
        assertEquals("$93.367.202", Money.format(new BigDecimal("93367202"), false));
        assertEquals("$93,3 Mio", Money.format(new BigDecimal("93367202"), true));
        assertMoney("1000000000", Money.parse("1b"));
        assertMoney("1500000", Money.parse("1,5mio"));
        assertEquals(null, Money.parse("abc"));
    }

    @Test
    void brokenSettingsAreRepaired() {
        Settings settings = new Settings();
        settings.display = null;
        settings.pageDelaySeconds = 0;
        settings.fix();
        assertEquals(Settings.Display.BEIDES, settings.display);
        assertTrue(settings.pageDelaySeconds >= 1.5);
    }

    @Test
    void privateMessages() {
        ChatMessages.Message out = ChatMessages.parse("[Nachricht] Du -> ViniMiner2: test");
        assertTrue(out.sent());
        assertEquals("ViniMiner2", out.player());
        ChatMessages.Message in = ChatMessages.parse("[Nachricht] ViniMiner2 → Du: hallo: du");
        assertTrue(!in.sent());
        assertEquals("hallo: du", in.text());
        assertEquals(null, ChatMessages.parse("Steve » [Nachricht] Alex -> Du: fake"));
    }

    @Test
    void saleMessages() {
        assertMoney("1296", SaleMessages.parse("[HugoSMP] +$1.296 (Basis: $810, Bonus: +$486 durch 1.6x)"));
        assertEquals(null, SaleMessages.parse("Steve » [HugoSMP] +$1.000.000"));
        assertEquals(null, SaleMessages.parse("[HugoSMP] Du hast $2 an ViniMiner2 gezahlt."));
    }

    @Test
    void walletDayAndDebts() {
        Wallet wallet = new Wallet();
        java.time.LocalDate day = java.time.LocalDate.of(2026, 12, 31);
        wallet.setGoal(new BigDecimal("100"));
        assertTrue(!wallet.income("Alex", new BigDecimal("60"), day));
        assertTrue(wallet.income(null, new BigDecimal("50"), day));
        assertMoney("110", wallet.today);
        assertTrue(wallet.rollover(day.plusDays(1)));
        assertMoney("0", wallet.today);
        assertMoney("110", wallet.pending.income);
        wallet.addDebt("Alex", new BigDecimal("10"), "", false);
        assertTrue(!wallet.settle("alex", new BigDecimal("4"), false));
        assertTrue(!wallet.settle("Alex", new BigDecimal("99"), true));
        assertTrue(wallet.settle("Alex", new BigDecimal("6"), false));
        assertMoney("60", wallet.topDonors(3).get(0).getValue());
    }
}
