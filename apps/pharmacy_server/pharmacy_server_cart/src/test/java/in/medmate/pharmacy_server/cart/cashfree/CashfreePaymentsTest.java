package in.medmate.pharmacy_server.cart.cashfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import org.junit.jupiter.api.Test;

class CashfreePaymentsTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void readsTheQrImageFromTheSessionPayload() throws Exception {
        assertThat(CashfreePayments.qrCode(
                        json.readTree("{\"data\":{\"payload\":{\"qrcode\":\"data:image/png;base64,abc\"}}}")))
                .isEqualTo("data:image/png;base64,abc");
    }

    @Test
    void aRefundIsAcceptedWhileCashfreeIsStillSettlingIt() throws Exception {
        assertThat(CashfreePayments.refundAccepted(json.readTree("{\"refund_status\":\"SUCCESS\"}")))
                .isTrue();
        assertThat(CashfreePayments.refundAccepted(json.readTree("{\"refund_status\":\"PENDING\"}")))
                .isTrue();
        assertThat(CashfreePayments.refundAccepted(json.readTree("{\"refund_status\":\"ONHOLD\"}")))
                .isTrue();
        assertThat(CashfreePayments.refundAccepted(json.readTree("{\"refund_status\":\"FAILED\"}")))
                .isFalse();
        assertThat(CashfreePayments.refundAccepted(null)).isFalse();
    }

    @Test
    void aSessionWithoutAQrIsRejected() throws Exception {
        assertThatThrownBy(() -> CashfreePayments.qrCode(json.readTree("{\"data\":{}}")))
                .isInstanceOf(ApiProblem.class)
                .hasMessage("Cashfree did not return a UPI QR");
        assertThatThrownBy(() -> CashfreePayments.qrCode(null))
                .isInstanceOf(ApiProblem.class)
                .hasMessage("Cashfree did not return a UPI QR");
    }
}
