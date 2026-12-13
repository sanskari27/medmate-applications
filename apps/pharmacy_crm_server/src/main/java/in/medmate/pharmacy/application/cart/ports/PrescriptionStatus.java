package in.medmate.pharmacy.application.cart.ports;

import java.util.UUID;

public interface PrescriptionStatus {

  String NONE = "none";

  String of(UUID accountId, UUID uploadId);
}
