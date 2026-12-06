package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class OrderRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void theFlowAdvancesOneStepAtATime() {
        assertThat(OrderRules.canReach("PRESCRIPTION_PENDING", "CONFIRMATION_PENDING"))
                .isTrue();
        assertThat(OrderRules.canReach("PRESCRIPTION_PENDING", "ASSIGNING_RIDER"))
                .isFalse();
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", "ASSIGNING_RIDER"))
                .isTrue();
        assertThat(OrderRules.canReach("ASSIGNING_RIDER", "RIDER_ASSIGNED")).isTrue();
        assertThat(OrderRules.canReach("RIDER_ASSIGNED", "RIDER_ARRIVED_PHARMACY"))
                .isTrue();
        assertThat(OrderRules.canReach("RIDER_ARRIVED_PHARMACY", "RIDER_ON_THE_WAY"))
                .isTrue();
        assertThat(OrderRules.canReach("RIDER_ASSIGNED", "RIDER_ON_THE_WAY")).isFalse();
        assertThat(OrderRules.canReach("RIDER_ON_THE_WAY", "RIDER_ARRIVED_CUSTOMER"))
                .isTrue();
        assertThat(OrderRules.canReach("RIDER_ON_THE_WAY", "DELIVERED")).isFalse();
        assertThat(OrderRules.canReach("RIDER_ARRIVED_CUSTOMER", "DELIVERED")).isTrue();
        assertThat(OrderRules.withRider("RIDER_ARRIVED_PHARMACY")).isTrue();
        assertThat(OrderRules.withRider("RIDER_ARRIVED_CUSTOMER")).isTrue();
        assertThat(OrderRules.withRider("RIDER_ASSIGNED")).isTrue();
        assertThat(OrderRules.withRider("RIDER_ON_THE_WAY")).isTrue();
        assertThat(OrderRules.withRider("DELIVERED")).isFalse();
        assertThat(OrderRules.withRider(null)).isFalse();
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", "RIDER_ASSIGNED"))
                .isFalse();
        assertThat(OrderRules.canReach("DELIVERED", "CONFIRMATION_PENDING")).isFalse();
        assertThat(OrderRules.canReach(null, "DELIVERED")).isFalse();
        assertThat(OrderRules.canReach("CONFIRMATION_PENDING", null)).isFalse();
    }

    @Test
    void arrivalRequiresOneHundredMetresOfThePharmacy() {
        assertThat(OrderRules.atPharmacy(12.98, 77.60, 12.98, 77.60)).isTrue();
        assertThat(OrderRules.atPharmacy(12.9808, 77.60, 12.98, 77.60)).isTrue();
        assertThat(OrderRules.atPharmacy(12.9820, 77.60, 12.98, 77.60)).isFalse();
        assertThat(OrderRules.atPharmacy(12.98, 77.60, null, 77.60)).isFalse();
        assertThat(OrderRules.atPharmacy(12.98, 77.60, 12.98, null)).isFalse();
        assertThat(OrderRules.atCustomer(12.9716, 77.5946, 12.9716, 77.5946)).isTrue();
        assertThat(OrderRules.atCustomer(12.9724, 77.5946, 12.9716, 77.5946)).isTrue();
        assertThat(OrderRules.atCustomer(12.9800, 77.6000, 12.9716, 77.5946)).isFalse();
        assertThat(OrderRules.atCustomer(12.9716, 77.5946, null, 77.5946)).isFalse();
        assertThat(OrderRules.atCustomer(12.9716, 77.5946, 12.9716, null)).isFalse();
    }

    @Test
    void initialStatusDependsOnRx() {
        assertThat(OrderRules.initialStatus(true)).isEqualTo("PRESCRIPTION_PENDING");
        assertThat(OrderRules.initialStatus(false)).isEqualTo("CONFIRMATION_PENDING");
    }

    @Test
    void decisionsParseApproveAndReject() throws Exception {
        ObjectNode approve = json.createObjectNode().put("decision", "verify");
        assertThat(OrderRules.decision(approve).kind()).isEqualTo("approve");
        ObjectNode accept = json.createObjectNode().put("decision", "accept");
        assertThat(OrderRules.decision(accept).kind()).isEqualTo("approve");
        ObjectNode reject = json.createObjectNode().put("decision", "reject").put("reason", "No Rx");
        assertThat(OrderRules.decision(reject).reason()).isEqualTo("No Rx");
        assertThat(OrderRules.decision(json.createObjectNode().put("decision", "reject"))
                        .problem())
                .isEqualTo("A rejection reason is required");
        assertThat(OrderRules.decision(null).problem()).isEqualTo("Decision is required");
    }

    @Test
    void finalAndCancellableStatuses() {
        assertThat(OrderRules.finalStatus("DELIVERED")).isTrue();
        assertThat(OrderRules.finalStatus("CANCELLED")).isTrue();
        assertThat(OrderRules.finalStatus("RIDER_ON_THE_WAY")).isFalse();
        assertThat(OrderRules.cancellable("PAYMENT_PENDING")).isTrue();
        assertThat(OrderRules.cancellable("PRESCRIPTION_PENDING")).isTrue();
        assertThat(OrderRules.cancellable("CONFIRMATION_PENDING")).isTrue();
        assertThat(OrderRules.cancellable("ASSIGNING_RIDER")).isFalse();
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
