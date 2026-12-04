package in.medmate.pharmacy_server.riders;

public final class RiderWorkRates {

    public static final int MAX_RUPEES = 100_000;

    private RiderWorkRates() {}

    public record Amounts(Integer perOrderRupees, Integer perKmRupees, Integer dailyBonusRupees) {}

    public static Amounts empty() {
        return new Amounts(null, null, null);
    }

    public static String problem(Amounts amounts) {
        if (amounts == null) return "Rates are required";
        String perOrder = amountProblem(amounts.perOrderRupees());
        if (perOrder != null) return perOrder;
        String perKm = amountProblem(amounts.perKmRupees());
        if (perKm != null) return perKm;
        return amountProblem(amounts.dailyBonusRupees());
    }

    private static String amountProblem(Integer value) {
        if (value == null) return null;
        if (value < 0 || value > MAX_RUPEES) {
            return "A rate must be a whole number of rupees from 0 to 100000";
        }
        return null;
    }
}
