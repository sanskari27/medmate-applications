package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.PayoutRules;
import in.medmate.pharmacy.domain.orders.PayoutRules.Payment;
import in.medmate.pharmacy.domain.orders.PharmacyPayout;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.PharmacyPayoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Money the platform collected for online orders and owes to the pharmacies. */
@Service
public class PayoutService {

  private static final LocalDate START = LocalDate.of(2020, 1, 1);
  // shortcut: one export holds at most this many orders, narrow the dates for more
  private static final int EXPORT_ROWS = 50_000;

  private final PharmacyPayoutRepository payouts;
  private final CustomerOrderPharmacyRepository shops;
  private final PharmacyRepository pharmacies;
  private final BigDecimal commissionPercent;
  private final AppClock clock;

  public PayoutService(
      PharmacyPayoutRepository payouts,
      CustomerOrderPharmacyRepository shops,
      PharmacyRepository pharmacies,
      @Value("${app.payouts.commission-percent:0}") BigDecimal commissionPercent,
      AppClock clock) {
    this.payouts = payouts;
    this.shops = shops;
    this.pharmacies = pharmacies;
    this.commissionPercent = commissionPercent;
    this.clock = clock;
  }

  /** Runs in the delivery transaction, so a delivered order always has its payout. */
  public void delivered(CustomerOrder order) {
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(order.getId())) {
      payouts.save(
          PharmacyPayout.due(
              order.getId(),
              shop.getPharmacyId(),
              shop.getMerchandise().subtract(shop.getDiscount()),
              commissionPercent,
              clock.instant()));
    }
  }

  /** The customer gets the money back, so the pharmacy is not owed it. */
  public void giveBack(UUID orderId, UUID pharmacyId, BigDecimal amount) {
    PharmacyPayout payout =
        payouts
            .lockByOrder(orderId, pharmacyId)
            .orElseThrow(() -> ApiException.conflict(PayoutRules.NOT_DELIVERED));
    if (PharmacyPayout.PAID.equals(payout.getStatus())) {
      throw ApiException.conflict(PayoutRules.SETTLED);
    }
    payout.giveBack(amount);
  }

  @Transactional(readOnly = true)
  public PayoutPage mine(String status, String from, String to, String page, String size) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), "reports:read")) {
      throw ApiException.forbidden("Payouts cannot be read");
    }
    return page(actor.pharmacyId(), status, from, to, page, size);
  }

  @Transactional(readOnly = true)
  public PayoutPage queue(
      UUID pharmacyId, String status, String from, String to, String page, String size) {
    finance();
    return page(pharmacyId, status, from, to, page, size);
  }

  @Transactional(readOnly = true)
  public String export(UUID pharmacyId, String status, String from, String to) {
    finance();
    List<List<String>> rows = new ArrayList<>();
    for (PayoutView row :
        views(find(pharmacyId, status, from, to, PageRequest.of(0, EXPORT_ROWS)).getContent())) {
      rows.add(
          List.of(
              row.id().toString(),
              row.orderId().toString(),
              row.pharmacyId().toString(),
              row.pharmacy(),
              row.deliveredAt().toString(),
              row.gross(),
              row.returned(),
              row.commission(),
              row.net(),
              row.status(),
              row.paidAt() == null ? "" : row.paidAt().toString(),
              row.reference() == null ? "" : row.reference()));
    }
    return PayoutRules.csv(rows);
  }

  @Transactional
  public PaidView pay(JsonNode body) {
    Principal actor = finance();
    Payment payment = OrderHttp.get(() -> PayoutRules.payment(body));
    List<PharmacyPayout> rows = payouts.lockAll(payment.ids());
    if (rows.size() != payment.ids().size()) {
      throw ApiException.notFound(PayoutRules.MISSING);
    }
    BigDecimal total = BigDecimal.ZERO.setScale(2);
    Instant now = clock.instant();
    for (PharmacyPayout row : rows) {
      if (PharmacyPayout.PAID.equals(row.getStatus())) {
        throw ApiException.conflict(PayoutRules.ALREADY);
      }
      row.pay(actor.accountId(), payment.reference(), now);
      total = total.add(row.getNet());
    }
    return new PaidView(rows.size(), OrderRules.text(total));
  }

  private PayoutPage page(
      UUID pharmacyId, String status, String from, String to, String page, String size) {
    int number = OrderHttp.get(() -> PayoutRules.number(page, 1, 999_999));
    int limit = OrderHttp.get(() -> PayoutRules.number(size, 25, 100));
    Page<PharmacyPayout> found =
        find(pharmacyId, status, from, to, PageRequest.of(number - 1, limit));
    return new PayoutPage(
        views(found.getContent()),
        OrderRules.text(payouts.due(pharmacyId == null, pharmacyId)),
        number,
        limit,
        found.getTotalElements());
  }

  private Page<PharmacyPayout> find(
      UUID pharmacyId, String status, String from, String to, Pageable page) {
    String wanted = OrderHttp.get(() -> PayoutRules.status(status));
    LocalDate first = OrderHttp.get(() -> PayoutRules.day(from, START));
    LocalDate last = OrderHttp.get(() -> PayoutRules.day(to, clock.today()));
    return payouts.search(
        wanted,
        pharmacyId == null,
        pharmacyId,
        first.atStartOfDay(clock.zone()).toInstant(),
        last.plusDays(1).atStartOfDay(clock.zone()).toInstant(),
        page);
  }

  private List<PayoutView> views(List<PharmacyPayout> rows) {
    Map<UUID, String> names = new HashMap<>();
    for (Pharmacy shop :
        pharmacies.findAllById(
            rows.stream().map(PharmacyPayout::getPharmacyId).distinct().toList())) {
      names.put(shop.getId(), shop.getName());
    }
    List<PayoutView> views = new ArrayList<>();
    for (PharmacyPayout row : rows) {
      views.add(
          new PayoutView(
              row.getId(),
              row.getOrderId(),
              row.getPharmacyId(),
              names.get(row.getPharmacyId()),
              row.getDeliveredAt(),
              OrderRules.text(row.getGross()),
              OrderRules.text(row.getReturned()),
              OrderRules.text(row.getCommission()),
              OrderRules.text(row.getNet()),
              row.getStatus(),
              row.getPaidAt(),
              row.getReference()));
    }
    return views;
  }

  private static Principal finance() {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.complianceReader(actor)) {
      throw ApiException.forbidden("Payouts are not allowed");
    }
    return actor;
  }

  public record PayoutView(
      UUID id,
      UUID orderId,
      UUID pharmacyId,
      String pharmacy,
      Instant deliveredAt,
      String gross,
      String returned,
      String commission,
      String net,
      String status,
      Instant paidAt,
      String reference) {}

  public record PayoutPage(List<PayoutView> payouts, String due, int page, int size, long total) {}

  public record PaidView(int count, String total) {}
}
