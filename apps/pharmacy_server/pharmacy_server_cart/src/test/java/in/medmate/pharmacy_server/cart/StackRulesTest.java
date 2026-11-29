package in.medmate.pharmacy_server.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StackRulesTest {

    private static final UUID V1 = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID V2 = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID V3 = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID V4 = UUID.fromString("00000000-0000-4000-8000-000000000004");
    private static final UUID V5 = UUID.fromString("00000000-0000-4000-8000-000000000005");
    private static final UUID V6 = UUID.fromString("00000000-0000-4000-8000-000000000006");

    @Test
    void theWorkedExampleReturnsExactlyTheFourMinimalStacksInOrder() {
        List<CartRules.Line> lines = lines(1, 2, 3, 4, 5);
        List<CartRules.Offer> offers = List.of(
                offer(V1, 1.0, "1", 3),
                offer(V1, 1.0, "3", 3),
                offer(V2, 1.0, "1", 3),
                offer(V2, 1.0, "2", 3),
                offer(V3, 1.0, "3", 3),
                offer(V3, 1.0, "4", 3),
                offer(V3, 1.0, "5", 3),
                offer(V4, 1.0, "2", 3),
                offer(V4, 1.0, "4", 3),
                offer(V4, 1.0, "5", 3),
                offer(V5, 2.0, "1", 3),
                offer(V5, 2.0, "2", 3),
                offer(V5, 2.0, "3", 3),
                offer(V5, 2.0, "4", 3),
                offer(V5, 2.0, "5", 3),
                offer(V6, 1.0, "4", 3),
                offer(V6, 1.0, "5", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.unfulfillableItems()).isEmpty();
        assertThat(selection.stacks())
                .extracting(StackRules.Stack::pharmacyIds)
                .containsExactly(List.of(V5), List.of(V1, V4), List.of(V2, V3), List.of(V1, V2, V6));
    }

    @Test
    void aLineNoPharmacyCanCoverLeavesNoStacks() {
        List<CartRules.Line> lines = lines(1, 2);
        List<CartRules.Offer> offers = List.of(offer(V1, 1.0, "1", 3), offer(V2, 1.0, "1", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.stacks()).isEmpty();
        assertThat(selection.unfulfillableItems()).containsExactly("2");
    }

    @Test
    void insufficientQuantityMakesTheLineUnfulfillable() {
        List<CartRules.Line> lines = List.of(new CartRules.Line("1", 5));
        List<CartRules.Offer> offers = List.of(offer(V1, 1.0, "1", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.stacks()).isEmpty();
        assertThat(selection.unfulfillableItems()).containsExactly("1");
    }

    @Test
    void aSinglePharmacyItemAppearsInEveryStack() {
        List<CartRules.Line> lines = lines(1, 2);
        List<CartRules.Offer> offers = List.of(
                offer(V1, 1.0, "1", 3),
                offer(V1, 1.0, "2", 3),
                offer(V2, 1.0, "1", 3),
                offer(V2, 1.0, "2", 3),
                offer(V3, 1.0, "1", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        // V3 is the only pharmacy covering line 2? No: V1 and V2 cover both lines.
        // V3 covers only line 1, so a stack of V3 alone is not full and V1/V2 stand alone.
        assertThat(selection.stacks())
                .extracting(StackRules.Stack::pharmacyIds)
                .containsExactly(List.of(V1), List.of(V2));
    }

    @Test
    void moreThanFiveStacksAreCappedAtFivePreferringFewerPharmacies() {
        List<CartRules.Line> lines = lines(1, 2, 3);
        List<CartRules.Offer> offers = List.of(
                offer(V1, 1.0, "1", 3),
                offer(V1, 1.0, "2", 3),
                offer(V1, 1.0, "3", 3),
                offer(V2, 1.0, "1", 3),
                offer(V2, 1.0, "2", 3),
                offer(V2, 1.0, "3", 3),
                offer(V3, 1.0, "1", 3),
                offer(V3, 1.0, "2", 3),
                offer(V3, 1.0, "3", 3),
                offer(V4, 1.0, "1", 3),
                offer(V4, 1.0, "2", 3),
                offer(V4, 1.0, "3", 3),
                offer(V5, 1.0, "1", 3),
                offer(V5, 1.0, "2", 3),
                offer(V5, 1.0, "3", 3),
                offer(V6, 1.0, "1", 3),
                offer(V6, 1.0, "2", 3),
                offer(V6, 1.0, "3", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.stacks()).hasSize(5);
        assertThat(selection.stacks()).allMatch(stack -> stack.pharmacyIds().size() == 1);
    }

    @Test
    void anEmptyCartHasNoStacks() {
        StackRules.Selection selection = StackRules.select(List.of(), List.of());

        assertThat(selection.stacks()).isEmpty();
        assertThat(selection.unfulfillableItems()).isEmpty();
    }

    @Test
    void assignmentPicksTheCheapestPharmacyInsideTheStack() {
        List<CartRules.Line> lines = List.of(new CartRules.Line("1", 1), new CartRules.Line("2", 1));
        List<CartRules.Offer> offers = List.of(expensive(V1, 1.0, "1"), offer(V2, 2.0, "1", 3), offer(V2, 2.0, "2", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.stacks()).extracting(StackRules.Stack::pharmacyIds).containsExactly(List.of(V2));
        StackRules.Stack cheapest = selection.stacks().get(0);
        assertThat(cheapest.assignment()).containsEntry("1", V2).containsEntry("2", V2);
        assertThat(cheapest.estimatedTotal()).isEqualByComparingTo("180.00");
    }

    @Test
    void deliveryIsChargedPerPharmacyShipment() {
        List<CartRules.Line> lines = List.of(new CartRules.Line("1", 1), new CartRules.Line("2", 1));
        List<CartRules.Offer> offers = List.of(offer(V1, 1.0, "1", 3), offer(V2, 9.0, "2", 3));

        StackRules.Selection selection = StackRules.select(lines, offers);

        assertThat(selection.stacks()).hasSize(1);
        StackRules.Stack stack = selection.stacks().get(0);
        assertThat(stack.pharmacyIds()).containsExactly(V1, V2);
        // 90 + 90 merchandise, 0 delivery for 1 km and 20 for 9 km.
        assertThat(stack.estimatedTotal()).isEqualByComparingTo("200.00");
    }

    private static List<CartRules.Line> lines(int... products) {
        java.util.ArrayList<CartRules.Line> lines = new java.util.ArrayList<>();
        for (int product : products) {
            lines.add(new CartRules.Line(String.valueOf(product), 1));
        }
        return lines;
    }

    private static CartRules.Offer offer(UUID pharmacyId, double distanceKm, String productId, int qty) {
        return new CartRules.Offer(
                pharmacyId,
                "Pharmacy " + pharmacyId,
                distanceKm,
                productId,
                new BigDecimal("100.00"),
                new BigDecimal("90.00"),
                qty);
    }

    private static CartRules.Offer expensive(UUID pharmacyId, double distanceKm, String productId) {
        return new CartRules.Offer(
                pharmacyId,
                "Pharmacy " + pharmacyId,
                distanceKm,
                productId,
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                3);
    }
}
