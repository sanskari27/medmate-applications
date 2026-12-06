package in.medmate.pharmacy_server.riders;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RiderWorkRates {

    public static final int MAX_RUPEES = 100_000;
    public static final int MAX_STAGES = 20;
    public static final int MAX_ORDERS = 10_000;

    private RiderWorkRates() {}

    /** One daily milestone. Reaching it pays {@code bonusRupees} on top of earlier stages. */
    public record Stage(int orderCount, int bonusRupees) {}

    public record StageDraft(Integer orderCount, Integer bonusRupees) {}

    public record Amounts(Integer perOrderRupees, Integer perKmRupees, List<Stage> dailyBonuses) {}

    public static Amounts empty() {
        return new Amounts(null, null, List.of());
    }

    public static String problem(Amounts amounts) {
        if (amounts == null) return "Rates are required";
        return problem(amounts.perOrderRupees(), amounts.perKmRupees(), drafts(amounts.dailyBonuses()));
    }

    public static String problem(Integer perOrderRupees, Integer perKmRupees, List<StageDraft> stages) {
        String perOrder = amountProblem(perOrderRupees);
        if (perOrder != null) return perOrder;
        String perKm = amountProblem(perKmRupees);
        if (perKm != null) return perKm;
        return stagesProblem(stages);
    }

    /** Stages whose order count the rider has reached today, summed. */
    public static int bonusRupees(List<Stage> stages, int completedOrders) {
        if (stages == null || completedOrders <= 0) return 0;
        long total = 0;
        for (Stage stage : stages) {
            if (stage != null && completedOrders >= stage.orderCount()) {
                total += stage.bonusRupees();
            }
        }
        if (total < 0) return 0;
        if (total > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) total;
    }

    public static List<Stage> stages(List<StageDraft> drafts) {
        List<Stage> stages = new ArrayList<>();
        if (drafts != null) {
            for (StageDraft draft : drafts) {
                stages.add(new Stage(draft.orderCount(), draft.bonusRupees()));
            }
        }
        stages.sort(Comparator.comparingInt(Stage::orderCount));
        return List.copyOf(stages);
    }

    private static List<StageDraft> drafts(List<Stage> stages) {
        if (stages == null) return null;
        List<StageDraft> drafts = new ArrayList<>();
        for (Stage stage : stages) {
            if (stage == null) {
                drafts.add(null);
            } else {
                drafts.add(new StageDraft(stage.orderCount(), stage.bonusRupees()));
            }
        }
        return drafts;
    }

    private static String stagesProblem(List<StageDraft> stages) {
        if (stages == null) return "Daily bonus stages are required";
        if (stages.size() > MAX_STAGES) return "At most 20 daily bonus stages";
        Set<Integer> seen = new HashSet<>();
        for (StageDraft stage : stages) {
            if (stage == null
                    || stage.orderCount() == null
                    || stage.orderCount() < 1
                    || stage.orderCount() > MAX_ORDERS) {
                return "A stage needs a whole order count from 1 to 10000";
            }
            if (!seen.add(stage.orderCount())) {
                return "Each daily bonus stage needs its own order count";
            }
            if (stage.bonusRupees() == null || stage.bonusRupees() < 0 || stage.bonusRupees() > MAX_RUPEES) {
                return "A stage bonus must be a whole number of rupees from 0 to 100000";
            }
        }
        return null;
    }

    private static String amountProblem(Integer value) {
        if (value == null) return null;
        if (value < 0 || value > MAX_RUPEES) {
            return "A rate must be a whole number of rupees from 0 to 100000";
        }
        return null;
    }
}
