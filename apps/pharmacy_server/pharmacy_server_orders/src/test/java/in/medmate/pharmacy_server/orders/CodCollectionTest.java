package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CodCollectionTest {

    @Test
    void cashOnDeliveryAtOrAboveOneRupeeIsDueUntilPaid() {
        assertThat(CodCollection.due("COD", "NOT_REQUIRED", new BigDecimal("1.00")))
                .isTrue();
        assertThat(CodCollection.due("COD", "PENDING", new BigDecimal("120.50")))
                .isTrue();
        assertThat(CodCollection.problem("COD", "PENDING", new BigDecimal("120.50")))
                .isEqualTo(CodCollection.DUE);
        assertThat(CodCollection.due("COD", "PAID", new BigDecimal("120.50"))).isFalse();
        assertThat(CodCollection.due("COD", "NOT_REQUIRED", new BigDecimal("0.99")))
                .isFalse();
        assertThat(CodCollection.due("UPI", "PENDING", new BigDecimal("120.50")))
                .isFalse();
        assertThat(CodCollection.due("COD", "PENDING", null)).isFalse();
        assertThat(CodCollection.problem("UPI", "PAID", new BigDecimal("10"))).isNull();
    }

    @Test
    void aDoorstepOrderIsACollectionAndCheckoutIsNot() {
        assertThat(CodCollection.collection("COD", "RIDER_ARRIVED_CUSTOMER")).isTrue();
        assertThat(CodCollection.collection("COD", "PAYMENT_PENDING")).isFalse();
        assertThat(CodCollection.collection("UPI", "RIDER_ARRIVED_CUSTOMER")).isFalse();
        assertThat(CodCollection.collection("COD", null)).isFalse();
    }
}
