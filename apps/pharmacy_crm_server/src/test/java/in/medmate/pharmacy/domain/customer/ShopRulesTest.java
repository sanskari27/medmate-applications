package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.customer.ShopRules.Hit;
import in.medmate.pharmacy.domain.customer.ShopRules.Place;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopRulesTest {

  private static final UUID NEAR = UUID.fromString("11111111-1111-4111-8111-111111111111");
  private static final UUID FAR = UUID.fromString("22222222-2222-4222-8222-222222222222");
  private static final UUID LATER = UUID.fromString("33333333-3333-4333-8333-333333333333");

  @Test
  void pageAndMoney() {
    new ShopRules();
    assertThat(ShopRules.page(null, null)).isEqualTo(new ShopRules.Page(1, 25));
    assertThat(ShopRules.page(" ", " ")).isEqualTo(new ShopRules.Page(1, 25));
    assertThat(ShopRules.page("2", "10")).isEqualTo(new ShopRules.Page(2, 10));
    invalid("0", "10");
    invalid("1", "0");
    invalid("1", "101");
    invalid("no", "10");
    invalid("1", "no");
    assertThat(ShopRules.money(new BigDecimal("18"))).isEqualTo("18.00");
    assertThat(ShopRules.money(new BigDecimal("18.005"))).isEqualTo("18.01");
  }

  @Test
  void nearbySkipsDistantPharmaciesAndFlagsPausedOnes() {
    assertThat(ShopRules.kilometres(12.9716, 77.5946, 12.9716, 77.5946))
        .isEqualByComparingTo("0.000");
    Place offline = place(NEAR, false, 12.9716, 77.5946);
    Place unpinned = new Place(FAR, "Pin", null, null, null, 77.0, true);
    Place missingLongitude = new Place(LATER, "Lng", null, null, 12.0, null, true);
    Place distant = place(FAR, true, 13.5, 77.5946);
    Place first = place(LATER, true, 12.9716, 77.5946);
    Place second = place(NEAR, true, 12.9716, 77.5946);
    List<Hit> hits =
        ShopRules.nearby(
            12.9716, 77.5946, List.of(offline, unpinned, missingLongitude, distant, first, second));
    assertThat(hits).extracting(Hit::id).containsExactly(NEAR, NEAR, LATER);
    assertThat(hits).extracting(Hit::acceptOnlineOrders).containsExactly(false, true, true);
    assertThat(ShopRules.pinned(List.of(unpinned, missingLongitude, distant)))
        .extracting(Hit::id)
        .containsExactly(FAR);
    assertThat(hits.get(0).distanceKm()).isEqualByComparingTo("0.000");
  }

  @Test
  void labelPrefersTheCatalogDisplayName() {
    assertThat(ShopRules.label("Catalog", " Display ", "Shelf")).isEqualTo("Display");
    assertThat(ShopRules.label(" Catalog ", " ", "Shelf")).isEqualTo("Catalog");
    assertThat(ShopRules.label(" ", null, "Shelf")).isEqualTo("Shelf");
    assertThat(ShopRules.label(null, null, "Shelf")).isEqualTo("Shelf");
  }

  @Test
  void shelfPutsPicturedProductsFirstThenName() {
    assertThat(ShopRules.shelf(true, "Zinc", "Z1", false, "Alpha", "A1")).isNegative();
    assertThat(ShopRules.shelf(false, "Alpha", "A1", true, "Zinc", "Z1")).isPositive();
    assertThat(ShopRules.shelf(true, "Alpha", "A1", true, "beta", "B1")).isNegative();
    assertThat(ShopRules.shelf(false, "Beta", "B1", false, "Alpha", "A1")).isPositive();
    assertThat(ShopRules.shelf(true, "Alpha", "A2", true, "Alpha", "A1")).isPositive();
    assertThat(ShopRules.shelf(true, "Alpha", "A1", true, "Alpha", "A1")).isZero();
  }

  private static Place place(UUID id, boolean online, double latitude, double longitude) {
    return new Place(id, "Sample", "12 Sample Street", "Bengaluru", latitude, longitude, online);
  }

  private static void invalid(String page, String size) {
    assertThatThrownBy(() -> ShopRules.page(page, size))
        .isInstanceOf(Invalid.class)
        .hasMessage(ShopRules.PAGE);
  }
}
