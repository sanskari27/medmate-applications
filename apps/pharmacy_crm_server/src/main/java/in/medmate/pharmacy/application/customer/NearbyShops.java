package in.medmate.pharmacy.application.customer;

import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.customer.OpenHours;
import in.medmate.pharmacy.domain.customer.ShopRules;
import in.medmate.pharmacy.domain.customer.ShopRules.Hit;
import in.medmate.pharmacy.domain.customer.ShopRules.Place;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import in.medmate.pharmacy.persistence.identity.PharmacyHourRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPin;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The approved shops that can deliver to an address, nearest first, and whether each is open. */
@Component
public class NearbyShops {

  private final PharmacyRepository pharmacies;
  private final PharmacyHourRepository hours;
  private final AppClock clock;

  public NearbyShops(PharmacyRepository pharmacies, PharmacyHourRepository hours, AppClock clock) {
    this.pharmacies = pharmacies;
    this.hours = hours;
    this.clock = clock;
  }

  public record Shop(Hit place, OpenHours.State hours) {}

  /** A null address skips the distance limit: the cart still shows prices before one is chosen. */
  public List<Shop> around(DeliveryAddress address) {
    List<Place> places = new ArrayList<>();
    for (PharmacyPin pin : pharmacies.pins()) {
      places.add(
          new Place(
              pin.getId(),
              pin.getName(),
              pin.getAddress(),
              pin.getCity(),
              pin.getLatitude(),
              pin.getLongitude(),
              pin.isAcceptOnlineOrders()));
    }
    List<Hit> hits =
        address == null
            ? ShopRules.pinned(places)
            : ShopRules.nearby(address.getLatitude(), address.getLongitude(), places);
    if (hits.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<PharmacyHour>> weeks = new HashMap<>();
    for (PharmacyHour row : hours.findByPharmacyIdIn(hits.stream().map(Hit::id).toList())) {
      weeks.computeIfAbsent(row.getPharmacyId(), id -> new ArrayList<>()).add(row);
    }
    ZonedDateTime now = clock.instant().atZone(clock.zone());
    List<Shop> shops = new ArrayList<>();
    for (Hit hit : hits) {
      shops.add(new Shop(hit, OpenHours.at(weeks.getOrDefault(hit.id(), List.of()), now)));
    }
    return shops;
  }
}
