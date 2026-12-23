package in.medmate.pharmacy.application.cart.ports;

import java.util.Map;
import java.util.UUID;

public interface PrescriptionStatus {

  String NONE = "none";

  String of(UUID accountId, UUID uploadId);

  /**
   * True when the order needs no prescription, or when a checked prescription still has room for
   * these packs. Packs on other orders with the same prescription are already used.
   */
  boolean covers(UUID accountId, UUID uploadId, UUID orderId, Map<String, Integer> packs);
}
