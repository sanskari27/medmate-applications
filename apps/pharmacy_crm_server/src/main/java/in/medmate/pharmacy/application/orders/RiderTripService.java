package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderOffer;
import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.orders.OrderParcelPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderTripService {

  private static final List<String> CARRYING =
      List.of(
          OrderRules.RIDER_ASSIGNED,
          OrderRules.RIDER_ARRIVED_PHARMACY,
          OrderRules.RIDER_ON_THE_WAY,
          OrderRules.RIDER_ARRIVED_CUSTOMER);

  private final CustomerOrderRepository orders;
  private final CustomerOrderPharmacyRepository shops;
  private final OrderOfferRepository offers;
  private final RiderLocationRepository locations;
  private final RiderWorkRatesRepository rates;
  private final RiderBusy duty;
  private final RiderEarnings earnings;
  private final RiderCash cash;
  private final OrderRewards rewards;
  private final DispatchSettings settings;
  private final OrderBook book;
  private final OrderViews views;
  private final OrderParcelPhotoRepository photos;
  private final PayoutService payouts;
  private final CustomerOrderEventRepository events;
  private final AppClock clock;

  public RiderTripService(
      CustomerOrderRepository orders,
      CustomerOrderPharmacyRepository shops,
      OrderOfferRepository offers,
      RiderLocationRepository locations,
      RiderWorkRatesRepository rates,
      RiderBusy duty,
      RiderEarnings earnings,
      RiderCash cash,
      OrderRewards rewards,
      DispatchSettings settings,
      OrderBook book,
      OrderViews views,
      OrderParcelPhotoRepository photos,
      PayoutService payouts,
      CustomerOrderEventRepository events,
      AppClock clock) {
    this.orders = orders;
    this.shops = shops;
    this.offers = offers;
    this.locations = locations;
    this.rates = rates;
    this.duty = duty;
    this.earnings = earnings;
    this.cash = cash;
    this.rewards = rewards;
    this.settings = settings;
    this.book = book;
    this.views = views;
    this.photos = photos;
    this.payouts = payouts;
    this.events = events;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<OrderView> list() {
    UUID riderId = rider();
    // The running trip comes first, so a rider can go on after a new install.
    List<CustomerOrder> rows =
        new ArrayList<>(orders.findByRiderAccountIdAndStatusIn(riderId, CARRYING));
    for (CustomerOrder order : orders.findByStatus(OrderRules.ASSIGNING_RIDER)) {
      if (order.getRiderAccountId() == null && near(order, riderId)) {
        rows.add(order);
      }
    }
    List<OrderView> shown = new ArrayList<>();
    for (CustomerOrder order : rows) {
      shown.add(views.rider(order, riderId.equals(order.getRiderAccountId())));
    }
    return shown;
  }

  @Transactional(readOnly = true)
  public OrderView get(UUID orderId) {
    CustomerOrder order = visible(orderId);
    return views.rider(order, OrderRules.carrying(order.getStatus()));
  }

  @Transactional
  public OrderView arrivedPharmacy(UUID orderId) {
    return moveNear(orderId, OrderRules.RIDER_ARRIVED_PHARMACY, true);
  }

  @Transactional
  public OrderView onTheWay(UUID orderId) {
    CustomerOrder order = carrying(orderId);
    OrderHttp.check(() -> OrderRules.step(order.getStatus(), OrderRules.RIDER_ON_THE_WAY));
    book.move(order, OrderRules.RIDER_ON_THE_WAY, null);
    return views.rider(order, true);
  }

  @Transactional
  public OrderView arrivedCustomer(UUID orderId) {
    return moveNear(orderId, OrderRules.RIDER_ARRIVED_CUSTOMER, false);
  }

  /** A wrong code must stay counted, so the refusal does not roll back. */
  @Transactional(noRollbackFor = ApiException.class)
  public OrderView deliveryOtp(UUID orderId, JsonNode body) {
    CustomerOrder order = carrying(orderId);
    if (order.isDeliveryOtpMatched()) {
      return views.rider(order, true);
    }
    String given = body == null || !body.isObject() ? null : text(body.get("otp"));
    String result =
        OrderRules.otpResult(order.getDeliveryOtp(), given, order.getDeliveryOtpAttempts());
    if (result == null) {
      order.setDeliveryOtpMatched(true);
      order.setUpdatedAt(clock.instant());
      orders.save(order);
      return views.rider(order, true);
    }
    if (order.getDeliveryOtpAttempts() < OrderRules.OTP_LOCK) {
      order.setDeliveryOtpAttempts(order.getDeliveryOtpAttempts() + 1);
      orders.save(order);
    }
    throw ApiException.badRequest(result);
  }

  @Transactional
  public OrderView parcelPhoto(UUID orderId, byte[] body, String contentType, String fileName) {
    if (body == null || body.length == 0) {
      throw ApiException.badRequest(OrderRules.PHOTO);
    }
    if (body.length > OrderRules.PHOTO_BYTES) {
      throw ApiException.badRequest(OrderRules.PHOTO_SIZE);
    }
    String type = OrderHttp.get(() -> OrderRules.photoType(contentType));
    String name = OrderRules.photoName(fileName);
    CustomerOrder order = carrying(orderId);
    if (!OrderRules.RIDER_ARRIVED_PHARMACY.equals(order.getStatus())) {
      throw ApiException.conflict(OrderRules.PHOTO_STATUS);
    }
    OrderParcelPhoto photo = photos.findById(orderId).orElse(null);
    if (photo == null) {
      photos.save(OrderParcelPhoto.open(orderId, type, name, body, clock.instant()));
    } else {
      photo.replace(type, name, body, clock.instant());
      photos.save(photo);
    }
    return views.rider(order, true);
  }

  /**
   * Without an amount this only shows the state. The rider app opens the payment card before any
   * cash is handed over, so the exact amount is the rider's statement that it was collected.
   */
  @Transactional
  public OrderView payment(UUID orderId, JsonNode body) {
    CustomerOrder order = carrying(orderId);
    if (!"COD".equals(order.getPaymentMethod())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    String given = body == null || !body.isObject() ? null : text(body.get("amount"));
    if (given == null || OrderRules.PAID.equals(order.getPaymentStatus())) {
      return views.rider(order, true);
    }
    if (!OrderRules.RIDER_ARRIVED_CUSTOMER.equals(order.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    BigDecimal amount = OrderHttp.get(() -> OrderRules.amount(given));
    if (!OrderRules.sameMoney(order.getPayable(), amount)) {
      throw ApiException.badRequest(OrderRules.AMOUNT);
    }
    order.setPaymentStatus(OrderRules.PAID);
    order.setUpdatedAt(clock.instant());
    orders.save(order);
    cash.collect(order.getRiderAccountId(), order.getId(), order.getPayable());
    return views.rider(order, true);
  }

  @Transactional
  public OrderView deliver(UUID orderId) {
    CustomerOrder order = carrying(orderId);
    OrderHttp.check(() -> OrderRules.step(order.getStatus(), OrderRules.DELIVERED));
    if (!order.isDeliveryOtpMatched()) {
      throw ApiException.badRequest(OrderRules.OTP_WRONG);
    }
    if (OrderRules.unpaidCod(order.getPaymentMethod(), order.getPaymentStatus())) {
      throw ApiException.conflict(OrderRules.UNPAID);
    }
    Integer earn = order.getRiderEarnRupees();
    UUID riderId = order.getRiderAccountId();
    rewards.grant(order);
    book.move(order, OrderRules.DELIVERED, null);
    payouts.delivered(order);
    if (earn != null && earn > 0) {
      earnings.creditEarn(riderId, order.getId(), earn);
    }
    long today =
        events.reachedBy(
            riderId, OrderRules.DELIVERED, clock.today().atStartOfDay(clock.zone()).toInstant());
    earnings.creditBonus(riderId, order.getId(), (int) today);
    return views.rider(order, true);
  }

  /** A rider who already holds or owes a lot of cash does not get more of it. */
  public boolean cashFull(CustomerOrder order, UUID riderId) {
    return "COD".equals(order.getPaymentMethod())
        && cash.sums(riderId).total().add(order.getPayable()).compareTo(settings.cashLimit()) > 0;
  }

  public void assign(CustomerOrder order, UUID riderId, int earn) {
    if (!OrderRules.ASSIGNING_RIDER.equals(order.getStatus())
        || order.getRiderAccountId() != null) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    if (duty.busy(riderId) || orders.existsByRiderAccountIdAndStatusIn(riderId, CARRYING)) {
      throw ApiException.conflict(OrderRules.BUSY);
    }
    if (cashFull(order, riderId)) {
      throw ApiException.conflict(OrderRules.CASH);
    }
    order.setRiderAccountId(riderId);
    order.setRiderEarnRupees(earn);
    duty.setBusy(riderId, true);
    try {
      orders.saveAndFlush(order);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.conflict(OrderRules.BUSY);
    }
    OrderOffer offer = offers.findById(order.getId()).orElse(null);
    if (offer != null && offer.getClosedAt() == null) {
      offer.close(clock.instant());
      offers.save(offer);
    }
    book.move(order, OrderRules.RIDER_ASSIGNED, null);
  }

  private OrderView moveNear(UUID orderId, String next, boolean pharmacyStop) {
    CustomerOrder order = carrying(orderId);
    OrderHttp.check(() -> OrderRules.step(order.getStatus(), next));
    RiderLocation fix = locations.findById(order.getRiderAccountId()).orElse(null);
    if (fix == null || !OrderRules.fresh(fix.getRecordedAt(), clock.instant())) {
      throw ApiException.conflict(OrderRules.STALE);
    }
    Double latitude;
    Double longitude;
    if (pharmacyStop) {
      CustomerOrderPharmacy shop = shop(order.getId());
      latitude = shop == null ? null : shop.getLatitude();
      longitude = shop == null ? null : shop.getLongitude();
    } else {
      latitude = order.getCustomerLatitude();
      longitude = order.getCustomerLongitude();
    }
    if (latitude == null
        || longitude == null
        || !OrderRules.arrived(fix.getLatitude(), fix.getLongitude(), latitude, longitude)) {
      throw ApiException.conflict(OrderRules.FAR);
    }
    book.move(order, next, null);
    return views.rider(order, true);
  }

  private CustomerOrder carrying(UUID orderId) {
    UUID riderId = rider();
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (riderId.equals(order.getRiderAccountId())) {
      return order;
    }
    throw ApiException.notFound(OrderRules.MISSING);
  }

  private CustomerOrder visible(UUID orderId) {
    UUID riderId = rider();
    CustomerOrder order =
        orders.findById(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (riderId.equals(order.getRiderAccountId())
        || (order.getRiderAccountId() == null
            && OrderRules.ASSIGNING_RIDER.equals(order.getStatus()))) {
      return order;
    }
    throw ApiException.notFound(OrderRules.MISSING);
  }

  private boolean near(CustomerOrder order, UUID riderId) {
    RiderLocation fix = locations.findById(riderId).orElse(null);
    CustomerOrderPharmacy shop = shop(order.getId());
    if (fix == null || shop == null || shop.getLatitude() == null || shop.getLongitude() == null) {
      return false;
    }
    return OrderRules.km(
            fix.getLatitude(), fix.getLongitude(), shop.getLatitude(), shop.getLongitude())
        <= 15;
  }

  private CustomerOrderPharmacy shop(UUID orderId) {
    List<CustomerOrderPharmacy> rows = shops.findByOrderIdOrderByPharmacyIdAsc(orderId);
    if (rows.isEmpty()) {
      return null;
    }
    return rows.get(0);
  }

  /** The pay is for the trip from the pharmacy to the customer. */
  public int earn(CustomerOrder order) {
    RiderWorkRates rate = rates.findById((short) 1).orElse(null);
    Integer perOrder = rate == null ? null : rate.getPerOrderRupees();
    Integer perKm = rate == null ? null : rate.getPerKmRupees();
    CustomerOrderPharmacy shop = shop(order.getId());
    double kilometers = 0;
    if (shop != null
        && shop.getLatitude() != null
        && shop.getLongitude() != null
        && order.getCustomerLatitude() != null
        && order.getCustomerLongitude() != null) {
      kilometers =
          OrderRules.km(
              shop.getLatitude(),
              shop.getLongitude(),
              order.getCustomerLatitude(),
              order.getCustomerLongitude());
    }
    return OrderRules.earn(perOrder, perKm, kilometers);
  }

  private static String text(JsonNode node) {
    if (node == null || !node.isTextual()) {
      return null;
    }
    return node.asText();
  }

  private static UUID rider() {
    Principal actor = CurrentPrincipal.require();
    if (actor.disabled() || actor.kind() != AccountKind.RIDER) {
      throw ApiException.forbidden(RiderRules.RIDER_ACCESS);
    }
    return actor.accountId();
  }
}
