package in.medmate.pharmacy_server.orders.cashfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy_server.cart.cashfree.CashfreeSignature;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CashfreeNoticesTest {

    @Test
    void aSignedSuccessSettlesTheOrder() {
        byte[] body =
                """
                {"type":"PAYMENT_SUCCESS_WEBHOOK","data":{"order":{"order_id":"order-1","order_amount":10.00},"payment":{"payment_status":"SUCCESS","payment_amount":10.50}}}
                """
                        .strip()
                        .getBytes(StandardCharsets.UTF_8);
        String signature = CashfreeSignature.sign("secret", "1700000000", body);
        List<String> paid = new ArrayList<>();
        CashfreeNotices.accept("1700000000", signature, body, "secret", new CashfreeNotices.Settlement() {
            @Override
            public void paid(String cashfreeOrderId, BigDecimal amount) {
                paid.add(cashfreeOrderId + " " + amount.toPlainString());
            }

            @Override
            public void failed(String cashfreeOrderId) {
                paid.add("failed");
            }
        });
        assertThat(paid).containsExactly("order-1 10.5");
    }

    @Test
    void aBadSignatureIsRejected() {
        byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> CashfreeNotices.accept("1700000000", "nope", body, "secret", unused()))
                .isInstanceOf(ApiProblem.class)
                .hasMessage("Webhook signature is not valid");
    }

    private static CashfreeNotices.Settlement unused() {
        return new CashfreeNotices.Settlement() {
            @Override
            public void paid(String cashfreeOrderId, BigDecimal amount) {}

            @Override
            public void failed(String cashfreeOrderId) {}
        };
    }
}
