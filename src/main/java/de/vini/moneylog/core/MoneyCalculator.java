package de.vini.moneylog.core;

import java.math.BigDecimal;
import java.util.List;

public final class MoneyCalculator {
    public record Totals(BigDecimal sent, BigDecimal received, BigDecimal net, int count) {
    }

    public static Totals calculate(List<Transaction> transactions) {
        BigDecimal sent = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        for (Transaction t : transactions) {
            if (t.direction() == Direction.SENT) sent = sent.add(t.amount());
            else received = received.add(t.amount());
        }
        return new Totals(sent, received, received.subtract(sent), transactions.size());
    }

    private MoneyCalculator() {
    }
}
