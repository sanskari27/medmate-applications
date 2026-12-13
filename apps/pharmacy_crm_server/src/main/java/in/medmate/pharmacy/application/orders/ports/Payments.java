package in.medmate.pharmacy.application.orders.ports;

import java.math.BigDecimal;
import java.util.UUID;

public interface Payments {

  Session open(Charge charge);

  void refund(Refund refund);

  Verified verify(String timestamp, byte[] body, String signature);

  String returnTarget(String orderId);

  record Charge(String orderId, BigDecimal amount, String phone, String method) {}

  record Session(String orderId, String sessionId) {}

  record Refund(String refundId, String orderId, BigDecimal amount) {}

  record Verified(boolean accepted, UUID orderId, BigDecimal amount, String status, String digest) {

    public static Verified rejected() {
      return new Verified(false, null, null, null, null);
    }
  }
}
