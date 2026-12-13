package in.medmate.pharmacy.infrastructure.cashfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.application.orders.ports.Payments.Charge;
import in.medmate.pharmacy.application.orders.ports.Payments.Refund;
import in.medmate.pharmacy.application.orders.ports.Payments.Verified;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.infrastructure.cashfree.SigningPayments.Crypto;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SigningPaymentsTest {

  private final SigningPayments payments = new SigningPayments("test-secret", null);

  @Test
  void missingSecretDoesNotInventACharge() {
    SigningPayments blank = new SigningPayments("  ", "https://app.example/return?ok=1");
    assertThatThrownBy(() -> blank.open(new Charge("1", BigDecimal.ONE, "9800011122", "CARD")))
        .isInstanceOf(ApiException.class)
        .hasMessage(OrderRules.UNCONFIGURED);
    assertThatThrownBy(() -> blank.refund(new Refund("r", "1", BigDecimal.ONE)))
        .hasMessage(OrderRules.UNCONFIGURED);
    assertThat(blank.verify("1", "{}".getBytes(StandardCharsets.UTF_8), "sig").accepted())
        .isFalse();
    assertThat(new SigningPayments(null, "  ").returnTarget(null))
        .startsWith("medmate-pharmacycustomer://payment/return?order_id=");
    assertThat(blank.returnTarget("a b")).contains("order_id=a+b").contains("&");
  }

  @Test
  void signsAndVerifiesTheTestSecret() {
    UUID orderId = UUID.fromString("00000000-0000-4000-8000-000000000010");
    byte[] body =
        ("{\"orderId\":\"" + orderId + "\",\"amount\":\"10.00\",\"status\":\"PAID\"}")
            .getBytes(StandardCharsets.UTF_8);
    String signature = payments.sign("100", body);
    Verified verified = payments.verify("100", body, signature);
    assertThat(verified.accepted()).isTrue();
    assertThat(verified.orderId()).isEqualTo(orderId);
    assertThat(verified.amount()).isEqualByComparingTo("10.00");
    byte[] failed =
        ("{\"orderId\":\"" + orderId + "\",\"amount\":\"10.00\",\"status\":\"FAILED\"}")
            .getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", failed, payments.sign("100", failed)).status())
        .isEqualTo("FAILED");
    assertThat(
            payments
                .open(new Charge(orderId.toString(), BigDecimal.ONE, "9800011122", "UPI"))
                .sessionId())
        .startsWith("sess-");
    payments.refund(new Refund("r", orderId.toString(), BigDecimal.ONE));
    assertThat(payments.verify(null, body, signature).accepted()).isFalse();
    assertThat(payments.verify(" ", body, signature).accepted()).isFalse();
    assertThat(payments.verify("100", body, null).accepted()).isFalse();
    assertThat(payments.verify("100", null, signature).accepted()).isFalse();
    assertThat(payments.verify("100", body, "nope").accepted()).isFalse();
    assertThat(
            payments
                .verify(
                    "100",
                    "[]".getBytes(StandardCharsets.UTF_8),
                    payments.sign("100", "[]".getBytes(StandardCharsets.UTF_8)))
                .accepted())
        .isFalse();
    byte[] missing = "{\"orderId\":\"x\"}".getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", missing, payments.sign("100", missing)).accepted()).isFalse();
    byte[] noStatus =
        ("{\"orderId\":\"" + orderId + "\",\"amount\":\"1.00\"}").getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", noStatus, payments.sign("100", noStatus)).accepted())
        .isFalse();
    byte[] noOrder = "{\"amount\":\"1.00\",\"status\":\"PAID\"}".getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", noOrder, payments.sign("100", noOrder)).accepted()).isFalse();
    byte[] badId =
        "{\"orderId\":\"not-a-uuid\",\"amount\":\"1.00\",\"status\":\"PAID\"}"
            .getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", badId, payments.sign("100", badId)).accepted()).isFalse();
    byte[] badStatus =
        ("{\"orderId\":\"" + orderId + "\",\"amount\":\"10.00\",\"status\":\"OPEN\"}")
            .getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", badStatus, payments.sign("100", badStatus)).accepted())
        .isFalse();
    byte[] badAmount =
        ("{\"orderId\":\"" + orderId + "\",\"amount\":\"nope\",\"status\":\"FAILED\"}")
            .getBytes(StandardCharsets.UTF_8);
    assertThat(payments.verify("100", badAmount, payments.sign("100", badAmount)).accepted())
        .isFalse();
    assertThatThrownBy(
            () ->
                new SigningPayments(
                        "test-secret",
                        "https://app.example/back",
                        new Crypto() {
                          @Override
                          public byte[] hmac(byte[] key, byte[] payload)
                              throws GeneralSecurityException {
                            throw new GeneralSecurityException("no");
                          }

                          @Override
                          public byte[] sha256(byte[] body) {
                            return new byte[] {1};
                          }
                        })
                    .sign("1", new byte[] {1}))
        .isInstanceOf(IllegalStateException.class);
    SigningPayments brokenDigest =
        new SigningPayments(
            "test-secret",
            "https://app.example/back",
            new Crypto() {
              @Override
              public byte[] hmac(byte[] key, byte[] payload) {
                return new byte[] {1};
              }

              @Override
              public byte[] sha256(byte[] payload) throws NoSuchAlgorithmException {
                throw new NoSuchAlgorithmException("no");
              }
            });
    assertThat(
            brokenDigest
                .verify("1", body, Base64.getEncoder().encodeToString(new byte[] {1}))
                .accepted())
        .isFalse();
    assertThatThrownBy(() -> payments.refund(null)).hasMessage(OrderRules.AMOUNT);
    assertThatThrownBy(() -> payments.refund(new Refund("r", "1", null)))
        .hasMessage(OrderRules.AMOUNT);
    assertThatThrownBy(() -> payments.refund(new Refund("r", "1", BigDecimal.ZERO)))
        .hasMessage(OrderRules.AMOUNT);
  }
}
