package in.medmate.pharmacy.domain.customer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class ShopRules {

  public static final BigDecimal MAX_KM = new BigDecimal("40.000");
  public static final String PAGE = "Page is not valid";
  public static final String PHARMACY = "Pharmacy was not found";

  private static final double EARTH_KM = 6371.0;

  ShopRules() {}

  public record Page(int page, int size) {}

  public record Place(
      UUID id,
      String name,
      String address,
      String city,
      Double latitude,
      Double longitude,
      boolean acceptOnlineOrders) {}

  public record Hit(
      UUID id,
      String name,
      String address,
      String city,
      double latitude,
      double longitude,
      BigDecimal distanceKm,
      boolean acceptOnlineOrders) {}

  public static Page page(String page, String size) {
    int number = page == null || page.isBlank() ? 1 : integer(page);
    int limit = size == null || size.isBlank() ? 25 : integer(size);
    if (number < 1 || limit < 1 || limit > 100) {
      throw new Invalid(PAGE);
    }
    return new Page(number, limit);
  }

  public static BigDecimal kilometres(
      double latitude, double longitude, double otherLatitude, double otherLongitude) {
    double lat = Math.toRadians(otherLatitude - latitude);
    double lon = Math.toRadians(otherLongitude - longitude);
    double chord =
        Math.sin(lat / 2) * Math.sin(lat / 2)
            + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(otherLatitude))
                * Math.sin(lon / 2)
                * Math.sin(lon / 2);
    double km = EARTH_KM * 2 * Math.atan2(Math.sqrt(chord), Math.sqrt(1 - chord));
    return BigDecimal.valueOf(km).setScale(3, RoundingMode.HALF_UP);
  }

  public static List<Hit> nearby(double latitude, double longitude, List<Place> places) {
    List<Hit> hits = new ArrayList<>();
    for (Place place : places) {
      if (place.latitude() == null || place.longitude() == null) {
        continue;
      }
      BigDecimal distance = kilometres(latitude, longitude, place.latitude(), place.longitude());
      if (distance.compareTo(MAX_KM) > 0) {
        continue;
      }
      hits.add(hit(place, distance));
    }
    hits.sort(Comparator.comparing(Hit::distanceKm).thenComparing(Hit::id));
    return hits;
  }

  /** Every place with a map pin, for a customer who has not chosen an address. */
  public static List<Hit> pinned(List<Place> places) {
    List<Hit> hits = new ArrayList<>();
    for (Place place : places) {
      if (place.latitude() != null && place.longitude() != null) {
        hits.add(hit(place, null));
      }
    }
    return hits;
  }

  private static Hit hit(Place place, BigDecimal distance) {
    return new Hit(
        place.id(),
        place.name(),
        place.address(),
        place.city(),
        place.latitude(),
        place.longitude(),
        distance,
        place.acceptOnlineOrders());
  }

  public static String label(String catalogName, String displayName, String inventoryName) {
    if (displayName != null && !displayName.isBlank()) {
      return displayName.trim();
    }
    if (catalogName != null && !catalogName.isBlank()) {
      return catalogName.trim();
    }
    return inventoryName;
  }

  public static String money(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  public static int shelf(
      boolean pictured,
      String name,
      String productId,
      boolean otherPictured,
      String otherName,
      String otherProductId) {
    if (pictured != otherPictured) {
      return pictured ? -1 : 1;
    }
    int names = name.compareToIgnoreCase(otherName);
    if (names != 0) {
      return names;
    }
    return productId.compareTo(otherProductId);
  }

  private static int integer(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException ex) {
      throw new Invalid(PAGE);
    }
  }
}
