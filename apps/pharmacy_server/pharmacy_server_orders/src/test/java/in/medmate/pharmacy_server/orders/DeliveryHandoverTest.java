package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class DeliveryHandoverTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void familyNeedsANameAndCustomerDoesNot() throws Exception {
        assertThat(DeliveryHandover.problem(null)).isEqualTo(DeliveryHandover.REQUIRED);
        assertThat(DeliveryHandover.problem(DeliveryHandover.read(null))).isEqualTo(DeliveryHandover.REQUIRED);
        assertThat(DeliveryHandover.problem(DeliveryHandover.read(json.readTree("[]"))))
                .isEqualTo(DeliveryHandover.REQUIRED);
        assertThat(DeliveryHandover.problem(DeliveryHandover.read(json.readTree("{}"))))
                .isEqualTo(DeliveryHandover.REQUIRED);
        assertThat(DeliveryHandover.problem(DeliveryHandover.read(json.readTree("{\"receiver\":\"neighbour\"}"))))
                .isEqualTo(DeliveryHandover.REQUIRED);
        assertThat(DeliveryHandover.problem(DeliveryHandover.read(json.readTree("{\"receiver\":\" customer \"}"))))
                .isNull();
        assertThat(DeliveryHandover.problem(
                        DeliveryHandover.read(json.readTree("{\"receiver\":\"customer\",\"receiverName\":\"Ravi\"}"))))
                .isEqualTo(DeliveryHandover.NAME_ONLY_FOR_FAMILY);
        assertThat(DeliveryHandover.problem(
                        DeliveryHandover.read(json.readTree("{\"receiver\":\"family\",\"receiverName\":\"   \"}"))))
                .isEqualTo(DeliveryHandover.NAME_REQUIRED);
        assertThat(DeliveryHandover.problem(
                        DeliveryHandover.read(json.readTree("{\"receiver\":\"family\",\"receiverName\":1}"))))
                .isEqualTo(DeliveryHandover.NAME_REQUIRED);

        DeliveryHandover.Receipt named =
                DeliveryHandover.read(json.readTree("{\"receiver\":\"family\",\"receiverName\":\"  Ravi   Kumar \"}"));
        assertThat(named.receiver()).isEqualTo("family");
        assertThat(named.name()).isEqualTo("Ravi Kumar");
        assertThat(DeliveryHandover.problem(named)).isNull();

        String tooLong = "A".repeat(DeliveryHandover.NAME_MAX + 1);
        assertThat(DeliveryHandover.problem(new DeliveryHandover.Receipt("family", tooLong)))
                .isEqualTo(DeliveryHandover.NAME_LONG);
        assertThat(DeliveryHandover.problem(
                        new DeliveryHandover.Receipt("family", "A".repeat(DeliveryHandover.NAME_MAX))))
                .isNull();
    }
}
