package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderRefundRulesTest {

    @Test
    void refundsThePayableExceptThePlatformFee() {
        assertThat(OrderRefundRules.amount(new BigDecimal("120.50"), new BigDecimal("9.00")))
                .isEqualByComparingTo("111.50");
        assertThat(OrderRefundRules.amount(new BigDecimal("9.00"), new BigDecimal("9.00")))
                .isNull();
        assertThat(OrderRefundRules.amount(new BigDecimal("8.00"), new BigDecimal("9.00")))
                .isNull();
        assertThat(OrderRefundRules.amount(null, null)).isNull();
    }

    @Test
    void refundIdIsTheOrderWithoutHyphens() {
        UUID orderId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
        assertThat(OrderRefundRules.refundId(orderId)).isEqualTo("000000000000400080000000000000aa");
    }
}
