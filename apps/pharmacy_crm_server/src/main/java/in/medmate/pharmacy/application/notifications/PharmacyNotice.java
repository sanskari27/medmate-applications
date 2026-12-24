package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PharmacyNotice {

  private final PharmacyInboxService inbox;
  private final CustomerOrderPharmacyRepository shops;

  public PharmacyNotice(PharmacyInboxService inbox, CustomerOrderPharmacyRepository shops) {
    this.inbox = inbox;
    this.shops = shops;
  }

  public void orderMoved(CustomerOrder order, String status) {
    if (order == null || status == null) {
      return;
    }
    if (OrderRules.CONFIRMATION_PENDING.equals(status)) {
      emitOrder(
          order,
          InboxRules.ORDER_NEW,
          "New order to accept",
          body(order, "A customer placed an order"),
          "order-new:");
      return;
    }
    if (OrderRules.RIDER_ARRIVED_PHARMACY.equals(status)) {
      emitOrder(
          order,
          InboxRules.RIDER_ARRIVED,
          "Rider at pharmacy",
          body(order, "The rider is waiting for the parcel"),
          "rider-arrived:");
    }
  }

  public void stillLooking(CustomerOrder order) {
    if (order == null) {
      return;
    }
    emitOrder(
        order,
        InboxRules.STILL_LOOKING,
        "Still looking for a rider",
        body(order, "Dispatch is still searching for a rider"),
        "still-looking:");
  }

  public void supportReply(UUID pharmacyId, UUID caseId, UUID messageId, String subject) {
    if (pharmacyId == null || caseId == null || messageId == null) {
      return;
    }
    inbox.record(
        pharmacyId,
        InboxRules.SUPPORT_REPLY,
        "Support replied",
        subject == null || subject.isBlank() ? "MedMate support sent a message" : subject,
        caseId.toString(),
        InboxRules.supportHref(caseId),
        "support-reply:" + messageId);
  }

  public void supportResolved(UUID pharmacyId, UUID caseId, String subject) {
    if (pharmacyId == null || caseId == null) {
      return;
    }
    inbox.record(
        pharmacyId,
        InboxRules.SUPPORT_RESOLVED,
        "Support case resolved",
        subject == null || subject.isBlank() ? "A support case was resolved" : subject,
        caseId.toString(),
        InboxRules.supportHref(caseId),
        "support-resolved:" + caseId);
  }

  /**
   * @param key the details and their state, so that each step comes once
   */
  public void bank(UUID pharmacyId, String key, String title, String body) {
    inbox.record(
        pharmacyId,
        InboxRules.PAYOUT_BANK,
        title,
        body.trim(),
        null,
        InboxRules.PAYOUTS_HREF,
        "payout-bank:" + key);
  }

  private void emitOrder(
      CustomerOrder order, String type, String title, String body, String prefix) {
    for (CustomerOrderPharmacy shop : shops(order.getId())) {
      inbox.record(
          shop.getPharmacyId(),
          type,
          title,
          body,
          order.getId().toString(),
          InboxRules.orderHref(order.getId()),
          prefix + order.getId());
    }
  }

  private List<CustomerOrderPharmacy> shops(UUID orderId) {
    return shops.findByOrderIdOrderByPharmacyIdAsc(orderId);
  }

  private static String body(CustomerOrder order, String fallback) {
    String name = order.getPatientName();
    if (name == null || name.isBlank()) {
      return fallback;
    }
    return name;
  }
}
