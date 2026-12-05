package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderSplitRulesTest {

    @Test
    void onePharmacyKeepsTheWholeCheckout() {
        UUID pharmacy = UUID.fromString("00000000-0000-4000-8000-000000000001");
        List<OrderSplitRules.Share> shares = OrderSplitRules.shares(
                List.of(part(pharmacy, "180.00", "0.00", "10.00")), fees("2.00", "3.00", "4.00", "20.00", "25.00"));

        assertThat(shares).hasSize(1);
        OrderSplitRules.Share share = shares.get(0);
        assertThat(share.payable()).isEqualByComparingTo("224.00");
        assertThat(share.codFee()).isEqualByComparingTo("20.00");
        assertThat(share.instantFee()).isEqualByComparingTo("25.00");
        assertThat(OrderSplitRules.goodsPayable(share)).isEqualByComparingTo("170.00");
    }

    @Test
    void feesFollowMerchandiseAndTheLastPharmacyAbsorbsRounding() {
        UUID first = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID second = UUID.fromString("00000000-0000-4000-8000-000000000002");
        UUID third = UUID.fromString("00000000-0000-4000-8000-000000000003");
        UUID fourth = UUID.fromString("00000000-0000-4000-8000-000000000004");
        List<OrderSplitRules.Share> shares = OrderSplitRules.shares(
                List.of(
                        part(first, "10.00", "0.00", "0.00"),
                        part(second, "10.00", "20.00", "0.00"),
                        part(third, "10.00", "0.00", "0.00"),
                        part(fourth, "10.00", "0.00", "0.00")),
                fees("0.00", "0.00", "0.00", "0.02", "0.00"));

        assertThat(shares)
                .extracting(OrderSplitRules.Share::codFee)
                .containsExactly(
                        new BigDecimal("0.01"), new BigDecimal("0.01"), new BigDecimal("0.00"), new BigDecimal("0.00"));
        assertThat(shares.stream().map(OrderSplitRules.Share::payable).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("60.02");
        assertThat(shares.get(1).payable()).isEqualByComparingTo("30.01");
    }

    private static OrderSplitRules.Part part(UUID pharmacyId, String merchandise, String delivery, String discount) {
        return new OrderSplitRules.Part(
                pharmacyId, new BigDecimal(merchandise), new BigDecimal(delivery), new BigDecimal(discount));
    }

    private static OrderSplitRules.Fees fees(String tax, String platform, String handling, String cod, String instant) {
        return new OrderSplitRules.Fees(
                new BigDecimal(tax),
                new BigDecimal(platform),
                new BigDecimal(handling),
                new BigDecimal(cod),
                new BigDecimal(instant));
    }
}
