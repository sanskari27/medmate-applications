package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.domain.customer.AddressRules;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.customer.ShopRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyHourRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPin;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class CustomerShopServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");

  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final InventoryProductRepository products = mock(InventoryProductRepository.class);
  private final CatalogProductService catalog = mock(CatalogProductService.class);
  private final PharmacyHourRepository hours = mock(PharmacyHourRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CustomerShopService service =
      new CustomerShopService(
          addresses,
          pharmacies,
          new NearbyShops(pharmacies, hours, clock),
          products,
          catalog,
          clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void nearbyUsesTheSelectedAddress() {
    when(addresses.findByAccountIdAndSelectedTrue(accountId)).thenReturn(Optional.empty());
    assertThat(service.nearby().pharmacies()).isEmpty();
    verify(pharmacies, never()).pins();

    when(addresses.findByAccountIdAndSelectedTrue(accountId))
        .thenReturn(
            Optional.of(DeliveryAddress.create(accountId, AddressRules.prepare(pin()), NOW)));
    when(pharmacies.pins()).thenReturn(List.of());
    assertThat(service.nearby().pharmacies()).isEmpty();

    when(pharmacies.pins())
        .thenReturn(
            List.of(
                new Pin(
                    pharmacyId,
                    "Sample",
                    "12 Sample Street",
                    "Bengaluru",
                    12.9716,
                    77.5946,
                    true)));
    var rows = service.nearby().pharmacies();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).pharmacyId()).isEqualTo(pharmacyId);
    assertThat(rows.get(0).distanceKm()).isEqualByComparingTo("0.000");
    assertThat(rows.get(0).name()).isEqualTo("Sample");
    assertThat(rows.get(0).acceptOnlineOrders()).isTrue();
    assertThat(rows.get(0).closed()).isFalse();

    // NOW is Sunday 10:00 in Kolkata.
    when(hours.findByPharmacyIdIn(List.of(pharmacyId)))
        .thenReturn(
            List.of(
                new PharmacyHour(
                    UUID.randomUUID(), pharmacyId, "sunday", false, "11:00", "20:00")));
    var shut = service.nearby().pharmacies().get(0);
    assertThat(shut.closed()).isTrue();
    assertThat(shut.opensAt()).isEqualTo(Instant.parse("2026-12-13T05:30:00Z"));
  }

  @Test
  void noAddressFindsEveryPinnedShop() {
    when(pharmacies.pins())
        .thenReturn(List.of(new Pin(pharmacyId, "Far", null, null, 28.6139, 77.2090, true)));
    assertThat(new NearbyShops(pharmacies, hours, clock).around(null))
        .extracting(shop -> shop.place().id())
        .containsExactly(pharmacyId);
  }

  @Test
  void shelfPagesTheOnlinePriceAndReadsTheCatalog() {
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy(true, true)));
    InventoryProduct drug = product("DR1", "Shelf drug");
    InventoryProduct goods = product("FM1", "Shelf goods");
    InventoryProduct plain = product("PL1", "Shelf plain");
    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));
    assertThat(service.shelf(pharmacyId, null, null).total()).isZero();
    verify(catalog, never()).many(any());

    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(drug), PageRequest.of(0, 1), 1));
    when(catalog.many("DR1"))
        .thenReturn(
            new PublicProducts(
                null,
                List.of(fmcg("DR1", List.of("https://cdn.example/fm.png"), List.of("Skin"))),
                List.of()));
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).name()).isEqualTo("Goods");
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).rxRequired()).isFalse();
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).category()).isEqualTo("Skin");
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).image())
        .isEqualTo("https://cdn.example/fm.png");

    when(catalog.many("DR1"))
        .thenReturn(
            new PublicProducts(
                List.of(
                    drug(
                        "DR1",
                        true,
                        List.of(" ", "https://cdn.example/dr1.png"),
                        Arrays.asList(null, "  ", "Pain"))),
                null,
                List.of()));
    var priced = service.shelf(pharmacyId, "1", "25").items().get(0);
    assertThat(priced.name()).isEqualTo("Display");
    assertThat(priced.rxRequired()).isTrue();
    assertThat(priced.onlinePrice()).isEqualTo("18.00");
    assertThat(priced.onlineMrp()).isEqualTo("20.00");
    assertThat(priced.category()).isEqualTo("Pain");
    assertThat(priced.image()).isEqualTo("https://cdn.example/dr1.png");
    assertThat(service.shelf(pharmacyId, "1", "25").total()).isEqualTo(1);

    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(drug, goods), PageRequest.of(0, 25), 2));
    when(catalog.many("DR1,FM1"))
        .thenReturn(
            new PublicProducts(List.of(drug("DR1", false)), List.of(fmcg("FM1")), List.of()));
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).name()).isEqualTo("Display");
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(1).pack()).isEqualTo("bottle");

    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(plain), PageRequest.of(0, 25), 1));
    when(catalog.many("PL1")).thenReturn(new PublicProducts(List.of(), List.of(), List.of("PL1")));
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).name()).isEqualTo("Shelf plain");
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).displayName()).isNull();
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).category()).isEqualTo("Other");

    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(drug), PageRequest.of(0, 1), 1));
    when(catalog.many("DR1"))
        .thenReturn(new PublicProducts(List.of(drug("DR1", true, null, null)), null, List.of()));
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).category()).isEqualTo("Other");
    assertThat(service.shelf(pharmacyId, "1", "25").items().get(0).image()).isNull();
  }

  @Test
  void shelfPrefersPicturedProductsThenName() {
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy(true, true)));
    InventoryProduct zinc = product("ZN1", "Zinc");
    InventoryProduct alpha = product("AL1", "Alpha");
    InventoryProduct beta = product("BE1", "Beta");
    when(products.shelf(any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(zinc, alpha, beta), PageRequest.of(0, 25), 3));
    when(catalog.many("ZN1,AL1,BE1"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("BE1", false, List.of("https://cdn.example/beta.png"))),
                List.of(fmcg("ZN1", List.of("https://cdn.example/zinc.png"))),
                List.of("AL1")));
    var first = service.shelf(pharmacyId, "1", "2");
    assertThat(first.total()).isEqualTo(3);
    assertThat(first.items())
        .extracting(CustomerShopService.Item::productId)
        .containsExactly("BE1", "ZN1");
    var second = service.shelf(pharmacyId, "2", "2");
    assertThat(second.items())
        .extracting(CustomerShopService.Item::productId)
        .containsExactly("AL1");
    assertThat(service.shelf(pharmacyId, "3", "2").items()).isEmpty();
  }

  @Test
  void shelfRejectsAMissingPharmacyAndABadPage() {
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.shelf(pharmacyId, "1", "25"))
        .isInstanceOf(ApiException.class)
        .hasMessage(ShopRules.PHARMACY);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy(false, false)));
    assertThatThrownBy(() -> service.shelf(pharmacyId, "1", "25")).hasMessage(ShopRules.PHARMACY);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy(true, false)));
    assertThatThrownBy(() -> service.shelf(pharmacyId, "1", "25")).hasMessage(ShopRules.PHARMACY);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy(true, true)));
    assertThatThrownBy(() -> service.shelf(pharmacyId, "0", "25")).hasMessage(ShopRules.PAGE);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.nearby())
        .isInstanceOf(ApiException.class)
        .hasMessage(in.medmate.pharmacy.domain.customer.CustomerAccess.DENIED);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.nearby()).isInstanceOf(ApiException.class);
  }

  private Pharmacy pharmacy(boolean approved, boolean online) {
    Pharmacy row = new Pharmacy(pharmacyId, UUID.randomUUID(), NOW);
    if (online) {
      row.applySubmission(
          new Pharmacy.OutletDraft(
              "Sample",
              null,
              null,
              "12 Sample Street",
              "Bengaluru",
              null,
              "560001",
              12.9716,
              77.5946,
              "[]",
              null,
              null,
              "pharmacy",
              null,
              null,
              null,
              null,
              null,
              false,
              false,
              null,
              null,
              null,
              true,
              false,
              false,
              false,
              null),
          NOW);
    }
    if (approved) {
      row.decide("approved", null, null);
    }
    return row;
  }

  private InventoryProduct product(String id, String name) {
    InventoryProduct row =
        InventoryProduct.create(
            pharmacyId, id, name, null, null, null, "10 tablets", null, true, 0);
    row.online(new BigDecimal("20.00"), new BigDecimal("18.00"));
    return row;
  }

  private static DrugPublic drug(String id, boolean rx) {
    return drug(id, rx, List.of());
  }

  private static DrugPublic drug(String id, boolean rx, List<String> images) {
    return drug(id, rx, images, List.of());
  }

  private static DrugPublic drug(
      String id, boolean rx, List<String> images, List<String> categories) {
    return new DrugPublic(
        id,
        "Catalog",
        " Display ",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        "strip",
        null,
        null,
        null,
        null,
        null,
        rx,
        null,
        null,
        null,
        null,
        false,
        categories,
        List.of(),
        List.of(),
        images,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static FmcgPublic fmcg(String id) {
    return fmcg(id, List.of());
  }

  private static FmcgPublic fmcg(String id, List<String> images) {
    return fmcg(id, images, List.of());
  }

  private static FmcgPublic fmcg(String id, List<String> images, List<String> categories) {
    return new FmcgPublic(
        id,
        "Goods",
        null,
        null,
        null,
        null,
        "bottle",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        categories,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        images);
  }

  private static Map<String, Object> pin() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("label", "home");
    body.put("line1", "12 Sample Street");
    body.put("line2", "Sample Layout");
    body.put("city", "Bengaluru");
    body.put("pincode", "560001");
    body.put("latitude", 12.9716);
    body.put("longitude", 77.5946);
    body.put("receiverName", "Asha Rao");
    body.put("receiverPhone", "+919800011122");
    body.put("selected", true);
    return body;
  }

  private record Pin(
      UUID id,
      String name,
      String address,
      String city,
      Double latitude,
      Double longitude,
      boolean online)
      implements PharmacyPin {

    @Override
    public UUID getId() {
      return id;
    }

    @Override
    public String getName() {
      return name;
    }

    @Override
    public String getAddress() {
      return address;
    }

    @Override
    public String getCity() {
      return city;
    }

    @Override
    public Double getLatitude() {
      return latitude;
    }

    @Override
    public Double getLongitude() {
      return longitude;
    }

    @Override
    public boolean isAcceptOnlineOrders() {
      return online;
    }
  }
}
