package app.lifemanager;

public final class RecordRulesTest {
    public static void main(String[] args) {
        verifiesMoneyUsesExactMinorUnits();
        rejectsInvalidMoneyAndQuantities();
        calculatesSavingsBalanceAndWithdrawals();
        System.out.println("RecordRulesTest: 3 tests passed");
    }

    private static void verifiesMoneyUsesExactMinorUnits() {
        equal(12345L, RecordRules.parseCents("123.45"));
        equal(0L, RecordRules.parseCents("0.00"));
        equal(-15000L, RecordRules.savingsBalance(25000L, 5000L, 45000L));
    }

    private static void rejectsInvalidMoneyAndQuantities() {
        invalid(() -> RecordRules.parseCents("1.001"));
        invalid(() -> RecordRules.parseCents("-0.01"));
        invalid(() -> RecordRules.parseCents("not-money"));
        invalid(() -> RecordRules.parseNonNegative("-1", "time"));
        invalid(() -> RecordRules.parseNonNegative("NaN", "progress"));
        equal(0.0, RecordRules.parseNonNegative("", "time"));
    }

    private static void calculatesSavingsBalanceAndWithdrawals() {
        equal(7500L, RecordRules.savingsBalance(5000L, 4000L, 1500L));
        equal(-2500L, RecordRules.savingsDelta("WITHDRAWAL", 2500L));
        equal(2500L, RecordRules.savingsDelta("DEPOSIT", 2500L));
        invalid(() -> RecordRules.savingsBalance(Long.MAX_VALUE, 1, 0));
    }

    private static void equal(long expected, long actual) {
        if (expected != actual) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void equal(double expected, double actual) {
        if (Double.compare(expected, actual) != 0) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void invalid(Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("Expected validation to reject the value.");
        } catch (IllegalArgumentException | ArithmeticException expected) {
            // Expected invalid input.
        }
    }
}
