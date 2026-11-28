package in.medmate.pharmacy_server.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class PartnerRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void aPharmacyInterestNeedsANameAreaAndMobile() {
        assertThat(PartnerRules.prepare(null).problem()).isEqualTo("Pharmacy details are required");
        ObjectNode body = json.createObjectNode();
        assertThat(PartnerRules.prepare(body).problem()).isEqualTo("Pharmacy name is required");
        body.put("pharmacyName", "H".repeat(121));
        assertThat(PartnerRules.prepare(body).problem()).isEqualTo("Pharmacy name is too long");
        body.put("pharmacyName", " HealthFirst ");
        assertThat(PartnerRules.prepare(body).problem()).isEqualTo("Area in Bengaluru is required");
        body.put("area", "A".repeat(121));
        assertThat(PartnerRules.prepare(body).problem()).isEqualTo("Area in Bengaluru is too long");
        body.put("area", " Jayanagar ");
        body.put("phone", "123");
        assertThat(PartnerRules.prepare(body).problem()).isEqualTo("Mobile number is not valid");
        body.put("phone", "9845012345");
        PartnerRules.Prepared prepared = PartnerRules.prepare(body);
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.values().pharmacyName()).isEqualTo("HealthFirst");
        assertThat(prepared.values().area()).isEqualTo("Jayanagar");
        assertThat(prepared.values().phone()).isEqualTo("+919845012345");
    }
}
