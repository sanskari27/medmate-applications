package in.medmate.pharmacy_server.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.medmate.pharmacy_server.coupons.CouponRules;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CartRulesTest {

    private static final UUID NEAR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID FAR = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");

    @Test
    void aFlatCouponDiscountsEachEligiblePharmacyGroup() {
        CouponRules.Snapshot coupon = new CouponRules.Snapshot(
                "SAVE50",
                "Save",
                "flat",
                new BigDecimal("50.00"),
                null,
                null,
                null,
                null,
                null,
                null,
                "all",
                List.of(),
                true);
        CouponRules.Quote near = CouponRules.quote(coupon, 0, 0, new BigDecimal("180.00"), NEAR, NOW);
        CouponRules.Quote far = CouponRules.quote(coupon, 0, 0, new BigDecimal("90.00"), FAR, NOW);

        assertThat(near.discount()).isEqualByComparingTo("50.00");
        assertThat(far.discount()).isEqualByComparingTo("50.00");
        assertThat(CartRules.payable(new BigDecimal("180.00"), near.discount(), new BigDecimal("0.00")))
                .isEqualByComparingTo("130.00");

        CouponRules.Snapshot selected = new CouponRules.Snapshot(
                "SHOP",
                "Shop",
                "flat",
                new BigDecimal("10.00"),
                null,
                null,
                null,
                null,
                null,
                null,
                "selected",
                List.of(NEAR),
                true);
        assertThat(CouponRules.quote(selected, 0, 0, new BigDecimal("90.00"), FAR, NOW)
                        .problem())
                .isEqualTo("Coupon does not apply at this pharmacy");
    }

    @Test
    void lineAndPharmacyInputAreChecked() throws Exception {
        ObjectMapper json = new ObjectMapper();
        ObjectNode line = json.createObjectNode();
        line.put("productId", "IN1");
        line.put("qty", 2);
        assertThat(CartRules.line(line).problem()).isNull();
        line.put("qty", 0);
        assertThat(CartRules.line(line).problem()).isEqualTo("Quantity must be from 1 to 99");

        ObjectNode body = json.createObjectNode();
        ArrayNode ids = body.putArray("pharmacyIds");
        ids.add(NEAR.toString());
        assertThat(CartRules.pharmacies(body).pharmacyIds()).containsExactly(NEAR);
        ids.add("nope");
        assertThat(CartRules.pharmacies(body).problem()).isEqualTo("Pharmacy is not valid");
    }

    @Test
    void paymentMethodInputIsChecked() throws Exception {
        ObjectMapper json = new ObjectMapper();
        ObjectNode body = json.createObjectNode();
        body.put("type", "cod");
        assertThat(CartRules.paymentMethod(body).type()).isEqualTo("COD");
        body.put("type", "WALLET");
        assertThat(CartRules.paymentMethod(body).problem()).isEqualTo("Payment method is not recognised");
        ObjectNode missing = json.createObjectNode();
        assertThat(CartRules.paymentMethod(missing).problem()).isEqualTo("Payment method is required");
    }

    @Test
    void deliveryTypeInputIsChecked() throws Exception {
        ObjectMapper json = new ObjectMapper();
        ObjectNode body = json.createObjectNode();
        body.put("type", "instant");
        assertThat(CartRules.deliveryType(body).type()).isEqualTo("INSTANT");
        body.put("type", "standard");
        assertThat(CartRules.deliveryType(body).type()).isEqualTo("STANDARD");
        body.put("type", "EXPRESS");
        assertThat(CartRules.deliveryType(body).problem()).isEqualTo("Delivery type is not recognised");
        ObjectNode missing = json.createObjectNode();
        assertThat(CartRules.deliveryType(missing).problem()).isEqualTo("Delivery type is required");
    }

    @Test
    void prescriptionInputIsChecked() throws Exception {
        ObjectMapper json = new ObjectMapper();
        ObjectNode body = json.createObjectNode();
        body.put("prescriptionUploadId", NEAR.toString());
        assertThat(CartRules.prescriptionUploadId(body)).isEqualTo(NEAR);
        body.put("prescriptionUploadId", "nope");
        assertThat(CartRules.prescriptionUploadId(body)).isNull();
        ObjectNode missing = json.createObjectNode();
        assertThat(CartRules.prescriptionUploadId(missing)).isNull();
    }
}
