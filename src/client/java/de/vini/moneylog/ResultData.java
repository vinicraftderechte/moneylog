package de.vini.moneylog;

import java.math.BigDecimal;

/** Ein fertiges Ergebnis (auch für Verlauf und Test). warning ist null, wenn alles vollständig ist. */
public record ResultData(String player, BigDecimal received, BigDecimal sent, int count, String warning) {
    public BigDecimal net() {
        return received.subtract(sent);
    }
}
