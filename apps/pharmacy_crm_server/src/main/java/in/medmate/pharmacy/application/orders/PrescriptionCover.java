package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Compares a stored order with its prescription. */
@Component
class PrescriptionCover {

  private final CustomerOrderLineRepository lines;
  private final PrescriptionStatus prescriptions;

  PrescriptionCover(CustomerOrderLineRepository lines, PrescriptionStatus prescriptions) {
    this.lines = lines;
    this.prescriptions = prescriptions;
  }

  boolean covers(CustomerOrder order) {
    Map<String, Integer> packs = new HashMap<>();
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
      if (line.isRequiresPrescription()) {
        packs.merge(line.getProductId(), line.getQty(), Integer::sum);
      }
    }
    return prescriptions.covers(
        order.getAccountId(), order.getPrescriptionUploadId(), order.getId(), packs);
  }
}
