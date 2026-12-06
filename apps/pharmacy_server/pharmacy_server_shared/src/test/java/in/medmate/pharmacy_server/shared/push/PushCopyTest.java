package in.medmate.pharmacy_server.shared.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PushCopyTest {

    private static final UUID ACCOUNT = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID SUBJECT = UUID.fromString("00000000-0000-4000-8000-000000000002");

    @Test
    void prescriptionAndMedicineCopy() {
        assertThat(PushCopy.prescriptionVerified(ACCOUNT, SUBJECT).title()).isEqualTo("Prescription verified");
        assertThat(PushCopy.prescriptionRejected(ACCOUNT, SUBJECT, "  blurry  ").body())
                .isEqualTo("blurry");
        assertThat(PushCopy.medicineAvailable(ACCOUNT, SUBJECT, "Crocin").body())
                .isEqualTo("Crocin can be added to your cart.");
        assertThat(PushCopy.medicineRejected(ACCOUNT, SUBJECT, null).body())
                .isEqualTo("Your medicine request was not accepted.");
    }

    @Test
    void orderPlacedSkipsPaymentAndPendingPrescription() {
        assertThat(PushCopy.orderStatus(null, "PAYMENT_PENDING", ACCOUNT, SUBJECT, null))
                .isEmpty();
        assertThat(PushCopy.orderStatus("PAYMENT_PENDING", "PRESCRIPTION_PENDING", ACCOUNT, SUBJECT, null))
                .isEmpty();
        assertThat(PushCopy.orderStatus(null, "CONFIRMATION_PENDING", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Order placed");
        assertThat(PushCopy.orderStatus("PAYMENT_PENDING", "CONFIRMATION_PENDING", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Order placed");
    }

    @Test
    void prescriptionApprovalDoesNotAlsoSayOrderPlaced() {
        assertThat(PushCopy.orderStatus("PRESCRIPTION_PENDING", "CONFIRMATION_PENDING", ACCOUNT, SUBJECT, null))
                .singleElement()
                .satisfies(notice -> {
                    assertThat(notice.title()).isEqualTo("Prescription verified");
                    assertThat(notice.type()).isEqualTo("order");
                });
    }

    @Test
    void assigningRiderAlertsTheCustomer() {
        assertThat(PushCopy.orderStatus("CONFIRMATION_PENDING", "ASSIGNING_RIDER", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::audience)
                .containsExactly(PushAudience.CUSTOMER);
    }

    @Test
    void laterOrderStatuses() {
        assertThat(PushCopy.orderStatus("ASSIGNING_RIDER", "RIDER_ASSIGNED", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Rider assigned");
        assertThat(PushCopy.orderStatus("RIDER_ASSIGNED", "RIDER_ARRIVED_PHARMACY", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Rider at the pharmacy");
        assertThat(PushCopy.orderStatus("RIDER_ASSIGNED", "RIDER_ON_THE_WAY", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("On the way");
        assertThat(PushCopy.orderStatus("RIDER_ON_THE_WAY", "RIDER_ARRIVED_CUSTOMER", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Rider has arrived");
        assertThat(PushCopy.orderStatus("RIDER_ON_THE_WAY", "DELIVERED", ACCOUNT, SUBJECT, null))
                .extracting(PushNotice::title)
                .containsExactly("Delivered");
        assertThat(PushCopy.orderStatus("CONFIRMATION_PENDING", "CANCELLED", ACCOUNT, SUBJECT, "Out of stock"))
                .singleElement()
                .satisfies(notice -> assertThat(notice.body()).isEqualTo("Out of stock"));
        assertThat(PushCopy.orderStatus("PRESCRIPTION_PENDING", "CANCELLED", ACCOUNT, SUBJECT, "Unreadable"))
                .singleElement()
                .satisfies(notice -> assertThat(notice.title()).isEqualTo("Prescription not verified"));
    }

    @Test
    void riderReviewCopy() {
        assertThat(PushCopy.riderApproved(ACCOUNT).audience()).isEqualTo(PushAudience.RIDER);
        assertThat(PushCopy.paymentCollected(ACCOUNT, SUBJECT, new BigDecimal("10"))
                        .body())
                .isEqualTo("₹10.00 collected for this order.");
        assertThat(PushCopy.paymentCollected(ACCOUNT, SUBJECT, new BigDecimal("10"))
                        .type())
                .isEqualTo("payment_collected");
        assertThat(PushCopy.riderRejected(ACCOUNT, "Upload a clearer licence").body())
                .isEqualTo("Upload a clearer licence");
    }
}
