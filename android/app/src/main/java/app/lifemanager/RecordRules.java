package app.lifemanager;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class RecordRules {
    private RecordRules() {
    }

    static long parseCents(String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw.trim()).setScale(2, RoundingMode.UNNECESSARY);
            if (amount.signum() < 0) {
                throw new IllegalArgumentException("Amounts cannot be negative.");
            }
            return amount.movePointRight(2).longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("Enter an amount with no more than two decimal places.");
        }
    }

    static double parseNonNegative(String raw, String name) {
        if (raw.trim().isEmpty()) {
            return 0;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (!Double.isFinite(value) || value < 0) {
                throw new IllegalArgumentException();
            }
            return value;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Enter a valid non-negative " + name + " value.");
        }
    }

    static long savingsBalance(long deposits, long extras, long withdrawals) {
        return Math.subtractExact(Math.addExact(deposits, extras), withdrawals);
    }

    static long savingsDelta(String kind, long cents) {
        return "WITHDRAWAL".equals(kind) ? Math.negateExact(cents) : cents;
    }
}
