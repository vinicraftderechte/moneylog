package de.vini.moneylog.core;

import java.math.BigDecimal;

public record Transaction(String date, String time, Direction direction, BigDecimal amount, String line) {
}
