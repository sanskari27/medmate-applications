package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrderRulesTest {

    @Test
    void theFlowAdvancesOneStepAtATime() {
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", "ORDER_CONFIRMED"))
                .isTrue();
        assertThat(OrderRules.canReach("ORDER_CONFIRMED", "RIDER_ASSIGNED")).isTrue();
        assertThat(OrderRules.canReach("RIDER_ASSIGNED", "RIDER_ON_THE_WAY")).isTrue();
        assertThat(OrderRules.canReach("RIDER_ON_THE_WAY", "DELIVERED")).isTrue();
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", "RIDER_ASSIGNED"))
                .isFalse();
        assertThat(OrderRules.canReach("DELIVERED", "CONFIRMATION_PENDING")).isFalse();
        assertThat(OrderRules.canReach("RIDER_ON_THE_WAY", "RIDER_ON_THE_WAY")).isFalse();
        assertThat(OrderRules.canReach(null, "DELIVERED")).isFalse();
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", null)).isFalse();
    }

    @Test
    void actionsMapToStatuses() {
        assertThat(OrderRules.advance("confirm").status()).isEqualTo("ORDER_CONFIRMED");
        assertThat(OrderRules.advance("assign-rider").status()).isEqualTo("RIDER_ASSIGNED");
        assertThat(OrderRules.advance("rider-on-the-way").status()).isEqualTo("RIDER_ON_THE_WAY");
        assertThat(OrderRules.advance("deliver").status()).isEqualTo("DELIVERED");
        assertThat(OrderRules.advance("teleport").problem()).isEqualTo("Action is not recognised");
        assertThat(OrderRules.advance(null).problem()).isEqualTo("Action is not recognised");
    }

    @Test
    void finalAndCancellableStatuses() {
        assertThat(OrderRules.finalStatus("DELIVERED")).isTrue();
        assertThat(OrderRules.finalStatus("CANCELLED")).isTrue();
        assertThat(OrderRules.finalStatus("RIDER_ON_THE_WAY")).isFalse();
        assertThat(OrderRules.cancellable("CONFIRMATION_PENDING")).isTrue();
        assertThat(OrderRules.cancellable("ORDER_CONFIRMED")).isFalse();
        assertThat(OrderRules.cancellable("DELIVERED")).isFalse();
    }

    @Test
    void deliveryMinutesMatchTheCustomerAppFormula() {
        assertThat(OrderRules.deliveryMinutes(0.4)).isEqualTo(15);
        assertThat(OrderRules.deliveryMinutes(1.0)).isEqualTo(15);
        assertThat(OrderRules.deliveryMinutes(1.2)).isEqualTo(20);
        assertThat(OrderRules.deliveryMinutes(3.2)).isEqualTo(30);
        assertThat(OrderRules.deliveryMinutesHigh(32)).isEqualTo(47);
    }
}
