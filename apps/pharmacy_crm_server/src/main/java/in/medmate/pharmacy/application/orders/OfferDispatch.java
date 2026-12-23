package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.application.orders.OrderViews.OrderView;
import in.medmate.pharmacy.application.riders.ports.RiderBusy;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderOffer;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.RiderRideOffer;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderOfferRepository;
import in.medmate.pharmacy.persistence.orders.RiderRideOfferRepository;
import in.medmate.pharmacy.persistence.riders.RiderLocationRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OfferDispatch {

  private static final Logger log = LoggerFactory.getLogger(OfferDispatch.class);

  private final OrderOfferRepository offers;
  private final RiderRideOfferRepository rides;
  private final CustomerOrderRepository orders;
  private final CustomerOrderPharmacyRepository shops;
  private final RiderProfileRepository profiles;
  private final RiderLocationRepository locations;
  private final RiderBusy duty;
  private final Notices notices;
  private final PharmacyNotice pharmacy;
  private final RiderTripService trips;
  private final OrderViews views;
  private final DispatchSettings settings;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public OfferDispatch(
      OrderOfferRepository offers,
      RiderRideOfferRepository rides,
      CustomerOrderRepository orders,
      CustomerOrderPharmacyRepository shops,
      RiderProfileRepository profiles,
      RiderLocationRepository locations,
      RiderBusy duty,
      Notices notices,
      PharmacyNotice pharmacy,
      RiderTripService trips,
      OrderViews views,
      DispatchSettings settings,
      TransactionTemplate transactions,
      AppClock clock) {
    this.offers = offers;
    this.rides = rides;
    this.orders = orders;
    this.shops = shops;
    this.profiles = profiles;
    this.locations = locations;
    this.duty = duty;
    this.notices = notices;
    this.pharmacy = pharmacy;
    this.trips = trips;
    this.views = views;
    this.settings = settings;
    this.transactions = transactions;
    this.clock = clock;
  }

  /** Starts, or restarts, the search for a rider. */
  @Transactional
  public void open(UUID orderId) {
    rides.deleteByOrderId(orderId);
    BigDecimal radius = BigDecimal.valueOf(settings.nearKm()).setScale(2);
    Instant now = clock.instant();
    OrderOffer offer = offers.findById(orderId).orElse(null);
    if (offer == null) {
      offers.save(OrderOffer.open(orderId, OrderRules.NEAR, radius, now));
    } else {
      offer.reopen(OrderRules.NEAR, radius, now);
    }
  }

  /** One transaction per order, so one bad order cannot stop the others. */
  public void run(Instant now) {
    for (UUID orderId : offers.dueIds(now)) {
      try {
        transactions.executeWithoutResult(
            state -> offers.findById(orderId).ifPresent(offer -> wave(offer, now)));
      } catch (RuntimeException exception) {
        log.error("Riders could not be offered order {}", orderId, exception);
      }
    }
  }

  @Transactional
  public OfferBody poll() {
    UUID riderId = rider();
    Instant now = clock.instant();
    RiderRideOffer best = null;
    for (RiderRideOffer row : rides.findByRiderIdAndStatus(riderId, "OFFERED")) {
      if (row.getExpiresAt().isBefore(now)) {
        row.expire();
        rides.save(row);
        continue;
      }
      if (best == null || row.getDistanceKm() < best.getDistanceKm()) {
        best = row;
      }
    }
    if (best == null) {
      return new OfferBody(null);
    }
    return new OfferBody(view(best));
  }

  @Transactional
  public OrderView approve(UUID orderId) {
    UUID riderId = rider();
    RiderRideOffer ride =
        rides
            .findByRiderIdAndOrderId(riderId, orderId)
            .orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!"OFFERED".equals(ride.getStatus()) || !ride.getExpiresAt().isAfter(clock.instant())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    CustomerOrder order =
        orders.lock(orderId).orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    ride.approve();
    rides.save(ride);
    trips.assign(order, riderId, ride.getEarnRupees());
    return views.rider(order, true);
  }

  @Transactional
  public void deny(UUID orderId) {
    UUID riderId = rider();
    RiderRideOffer ride =
        rides
            .findByRiderIdAndOrderId(riderId, orderId)
            .orElseThrow(() -> ApiException.notFound(OrderRules.MISSING));
    if (!"OFFERED".equals(ride.getStatus())) {
      throw ApiException.conflict(OrderRules.STEP);
    }
    ride.deny(clock.instant());
    rides.save(ride);
  }

  private void wave(OrderOffer offer, Instant now) {
    CustomerOrder order = orders.findById(offer.getOrderId()).orElse(null);
    if (order == null || !OrderRules.ASSIGNING_RIDER.equals(order.getStatus())) {
      offer.close(now);
      offers.save(offer);
      return;
    }
    if (OrderRules.offersRiders(offer.getWave())) {
      notify(order, offer, now);
    } else {
      notices.send(
          new Notice(
              order.getAccountId(),
              Audience.CUSTOMER,
              "order",
              "Still looking",
              "We are still looking for a rider",
              order.getId().toString()));
      pharmacy.stillLooking(order);
    }
    String next = OrderRules.nextWave(offer.getWave());
    offer.advance(
        next,
        BigDecimal.valueOf(settings.radius(next)).setScale(2),
        now.plusSeconds(settings.offerSeconds()));
    offers.save(offer);
  }

  private void notify(CustomerOrder order, OrderOffer offer, Instant now) {
    CustomerOrderPharmacy shop = shop(order.getId());
    if (shop == null || shop.getLatitude() == null || shop.getLongitude() == null) {
      return;
    }
    double radius = settings.radius(offer.getWave());
    List<Candidate> candidates = new ArrayList<>();
    Instant since = now.minusSeconds(OrderRules.DENIAL_SECONDS);
    for (RiderProfile profile : profiles.findByOnlineTrue()) {
      UUID riderId = profile.getAccountId();
      if (duty.busy(riderId)
          || rides.existsByRiderIdAndStatusAndDeniedAtAfter(riderId, "DENIED", since)) {
        continue;
      }
      RiderRideOffer earlier = rides.findByRiderIdAndOrderId(riderId, order.getId()).orElse(null);
      if (earlier != null && !earlier.missed(now)) {
        continue;
      }
      if (trips.cashFull(order, riderId)) {
        continue;
      }
      RiderLocation fix = locations.findById(riderId).orElse(null);
      if (fix == null) {
        continue;
      }
      double kilometers =
          OrderRules.km(
              fix.getLatitude(), fix.getLongitude(), shop.getLatitude(), shop.getLongitude());
      if (kilometers > radius) {
        continue;
      }
      candidates.add(new Candidate(riderId, kilometers, earlier));
    }
    candidates.sort(Comparator.comparingDouble(Candidate::kilometers));
    int count = 0;
    int earn = trips.earn(order);
    for (Candidate candidate : candidates) {
      if (count >= settings.limit()) {
        break;
      }
      Instant expires = now.plusSeconds(settings.offerSeconds());
      if (candidate.earlier() == null) {
        rides.save(
            RiderRideOffer.open(
                candidate.riderId(), order.getId(), candidate.kilometers(), earn, expires));
      } else {
        candidate.earlier().offerAgain(candidate.kilometers(), earn, expires);
      }
      notices.send(
          new Notice(
              candidate.riderId(),
              Audience.RIDER,
              "order_available",
              "New delivery",
              "A pharmacy order is ready",
              order.getId().toString()));
      count += 1;
    }
  }

  private CustomerOrderPharmacy shop(UUID orderId) {
    List<CustomerOrderPharmacy> rows = shops.findByOrderIdOrderByPharmacyIdAsc(orderId);
    if (rows.isEmpty()) {
      return null;
    }
    return rows.get(0);
  }

  private static UUID rider() {
    Principal actor = CurrentPrincipal.require();
    if (actor.disabled() || actor.kind() != AccountKind.RIDER) {
      throw ApiException.forbidden("Rider access is required");
    }
    return actor.accountId();
  }

  private static RideView view(RiderRideOffer row) {
    return new RideView(
        row.getOrderId(),
        row.getDistanceKm(),
        row.getEarnRupees(),
        row.getExpiresAt(),
        row.getStatus());
  }

  public record OfferBody(RideView offer) {}

  public record RideView(
      UUID orderId, double distanceKm, int earnRupees, Instant expiresAt, String status) {}

  private record Candidate(UUID riderId, double kilometers, RiderRideOffer earlier) {}
}
