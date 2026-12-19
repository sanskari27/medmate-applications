package in.medmate.pharmacy.application.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.domain.cart.CustomerCart;
import in.medmate.pharmacy.domain.cart.CustomerCartLine;
import in.medmate.pharmacy.domain.cart.CustomerCartPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.stock.OnlineOffer;
import in.medmate.pharmacy.persistence.cart.CustomerCartLineRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartPharmacyRepository;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CartQuoteTest {

  private static final UUID ACCOUNT = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private static final UUID LOW = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID MID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID HIGH = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");

  private final CustomerCartLineRepository lines = mock(CustomerCartLineRepository.class);
  private final CustomerCartPharmacyRepository links = mock(CustomerCartPharmacyRepository.class);
  private final InventoryProductRepository products = mock(InventoryProductRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final CatalogProductService catalog = mock(CatalogProductService.class);
  private final CouponService coupons = mock(CouponService.class);
  private final PrescriptionStatus prescriptions = (accountId, uploadId) -> "none";
  private final CartFees fees =
      new CartFees(
          new BigDecimal("5.00"),
          new BigDecimal("10.00"),
          new BigDecimal("0.00"),
          new BigDecimal("20.00"),
          new BigDecimal("25.00"));
  private final CartQuote quote =
      new CartQuote(
          lines, links, products, pharmacies, addresses, catalog, coupons, prescriptions, fees);

  @BeforeEach
  void stubs() {
    when(links.findByAccountIdOrderByPharmacyIdAsc(ACCOUNT)).thenReturn(List.of());
    when(addresses.findByAccountIdAndSelectedTrue(ACCOUNT)).thenReturn(Optional.empty());
  }

  @Test
  void emptyCartDoesNotInventAPrice() {
    Cart cart = quote.build(ACCOUNT, null);

    assertThat(cart.lines()).isEmpty();
    assertThat(cart.stacks()).isEmpty();
    assertThat(cart.totals().payable()).isEqualTo("0.00");
    assertThat(cart.totals().handlingFee()).isEqualTo("0.00");
    assertThat(cart.totals().currency()).isEqualTo("INR");
    assertThat(cart.notice()).isEqualTo("Select a delivery address");
    assertThat(cart.checkoutBlockers()).contains("EMPTY_CART", "SELECT_ADDRESS");
    assertThat(cart.checkoutAllowed()).isFalse();
    assertThat(cart.selectionSource()).isEqualTo("recommended");
    assertThat(cart.paymentMethods())
        .extracting(CartQuote.PayMethod::type)
        .containsExactly("COD", "CARD", "UPI");
    assertThat(cart.deliveryTypes())
        .extracting(CartQuote.ShipMethod::fee)
        .containsExactly("0.00", "25.00");
    assertThat(cart.coupon()).isNull();
    assertThat(cart.prescriptionUploadId()).isNull();
    verify(catalog, never()).many(any());
    verify(products, never()).offersFor(any());
  }

  @Test
  void pricesFromTheCurrentOnlinePrice() {
    CustomerCart cart = CustomerCart.open(ACCOUNT, NOW);
    when(lines.findByAccountIdOrderByProductIdAsc(ACCOUNT))
        .thenReturn(List.of(CustomerCartLine.create(ACCOUNT, "CART1", 1)));
    when(products.offersFor(any()))
        .thenReturn(
            List.of(
                offer(LOW, "CART1", "90.00"),
                offer(MID, "CART1", "80.00"),
                offer(HIGH, "CART1", "90.00")));
    Pharmacy low = pharmacy(LOW, "Low");
    Pharmacy mid = pharmacy(MID, "Mid");
    when(pharmacies.findAllById(any())).thenReturn(List.of(low, mid));
    when(catalog.many(any()))
        .thenReturn(
            new PublicProducts(
                List.of(
                    drug("CART1", "  Crocin  ", true, List.of("  ", "https://cdn.example/a.png"))),
                List.of(),
                List.of()));

    Cart view = quote.build(ACCOUNT, cart);

    assertThat(view.lines()).hasSize(1);
    assertThat(view.lines().get(0).name()).isEqualTo("Crocin");
    assertThat(view.lines().get(0).image()).isEqualTo("https://cdn.example/a.png");
    assertThat(view.lines().get(0).onlinePrice()).isEqualTo("80.00");
    assertThat(view.lines().get(0).onlineMrp()).isEqualTo("100.00");
    assertThat(view.lines().get(0).lineTotal()).isEqualTo("80.00");
    assertThat(view.lines().get(0).assignedPharmacyId()).isEqualTo(MID);
    assertThat(view.lines().get(0).available()).isTrue();
    assertThat(view.lines().get(0).requiresPrescription()).isTrue();
    assertThat(view.lines().get(0).alternatives())
        .extracting(CartQuote.Alternative::pharmacyId)
        .containsExactly(MID, LOW, HIGH);
    assertThat(view.lines().get(0).alternatives().get(2).pharmacyName()).isNull();
    assertThat(view.pharmacies()).isSameAs(view.stacks().get(0).pharmacies());
    assertThat(view.pharmacies().get(0).payable()).isEqualTo("80.00");
    assertThat(view.pharmacies().get(0).discount()).isEqualTo("0.00");
    assertThat(view.stacks().get(0).estimatedTotal()).isEqualTo("80.00");
    assertThat(view.totals().payable()).isEqualTo("95.00");
    assertThat(view.prescription().required()).isTrue();
    assertThat(view.prescription().items().get(0).status()).isEqualTo("NOT_UPLOADED");
    assertThat(view.checkoutBlockers()).contains("PRESCRIPTION_REQUIRED", "SELECT_PAYMENT_METHOD");
    assertThat(view.selectionSource()).isEqualTo("recommended");
    verify(products, never()).offersAt(any(), any());
  }

  @Test
  void flatCouponIsSubtractedOnce() {
    CustomerCart cart = CustomerCart.open(ACCOUNT, NOW);
    cart.coupon("SAVE50", NOW);
    when(lines.findByAccountIdOrderByProductIdAsc(ACCOUNT))
        .thenReturn(
            List.of(
                CustomerCartLine.create(ACCOUNT, "B", 2),
                CustomerCartLine.create(ACCOUNT, "A", 1)));
    when(products.offersFor(any()))
        .thenReturn(List.of(offer(LOW, "A", "90.00"), offer(HIGH, "B", "90.00")));
    Pharmacy low = pharmacy(LOW, "Low");
    Pharmacy high = pharmacy(HIGH, "High");
    when(pharmacies.findAllById(any())).thenReturn(List.of(low, high));
    when(catalog.many(any()))
        .thenReturn(
            new PublicProducts(
                List.of(drug("A", null, false, null), drug("B", null, false, null)),
                List.of(),
                List.of()));
    when(coupons.quote(any(), any(), any(), any()))
        .thenReturn(
            new CouponRules.Quote(
                new BigDecimal("270.00"), new BigDecimal("50.00"), new BigDecimal("220.00"), null));

    Cart view = quote.build(ACCOUNT, cart);

    assertThat(view.lines()).extracting(CartQuote.Line::productId).containsExactly("A", "B");
    assertThat(view.pharmacies())
        .extracting(CartQuote.PharmacyLine::payable)
        .containsExactly("90.00", "180.00");
    assertThat(view.pharmacies())
        .extracting(CartQuote.PharmacyLine::discount)
        .containsExactly("0.00", "0.00");
    assertThat(view.pharmacies()).isSameAs(view.stacks().get(0).pharmacies());
    assertThat(view.stacks().get(0).estimatedTotal()).isEqualTo("220.00");
    assertThat(view.totals().discount()).isEqualTo("50.00");
    assertThat(view.totals().merchandise()).isEqualTo("270.00");
    assertThat(view.totals().payable()).isEqualTo("235.00");
    assertThat(view.coupon().code()).isEqualTo("SAVE50");
    assertThat(view.coupon().problem()).isNull();
    assertThat(view.selectionSource()).isEqualTo("recommended");
  }

  @Test
  void fmcgNameAndAMissingProduct() {
    CustomerCart cart = CustomerCart.open(ACCOUNT, NOW);
    when(lines.findByAccountIdOrderByProductIdAsc(ACCOUNT))
        .thenReturn(List.of(CustomerCartLine.create(ACCOUNT, "SOAP", 1)));
    when(products.offersFor(any())).thenReturn(List.of(offer(LOW, "SOAP", "15.00")));
    when(pharmacies.findAllById(any())).thenReturn(List.of());
    when(catalog.many(any()))
        .thenReturn(
            new PublicProducts(
                List.of(), List.of(fmcg("OTHER", "Other"), fmcg("SOAP", "Soap")), List.of()));

    Cart view = quote.build(ACCOUNT, cart);

    assertThat(view.lines().get(0).name()).isEqualTo("Soap");
    assertThat(view.lines().get(0).requiresPrescription()).isFalse();
    assertThat(view.lines().get(0).image()).isNull();
    assertThat(view.pharmacies().get(0).name()).isNull();
  }

  @Test
  void unknownProductKeepsTheLineAndABadCouponDoesNotDiscount() {
    CustomerCart cart = CustomerCart.open(ACCOUNT, NOW);
    cart.coupon("SAVE50", NOW);
    when(lines.findByAccountIdOrderByProductIdAsc(ACCOUNT))
        .thenReturn(
            List.of(
                CustomerCartLine.create(ACCOUNT, "CART1", 2),
                CustomerCartLine.create(ACCOUNT, "GONE", 1)));
    when(products.offersFor(any())).thenReturn(List.of(offer(LOW, "CART1", "90.00")));
    Pharmacy low = pharmacy(LOW, "Low");
    when(pharmacies.findAllById(any())).thenReturn(List.of(low));
    when(catalog.many(any()))
        .thenReturn(
            new PublicProducts(
                List.of(drug("CART1", null, false, null)), List.of(), List.of("GONE")));
    when(coupons.quote(any(), any(), any(), any()))
        .thenReturn(new CouponRules.Quote(null, null, null, CouponRules.BELOW_MIN));

    Cart view = quote.build(ACCOUNT, cart);

    assertThat(view.lines()).extracting(CartQuote.Line::name).containsExactly("Product", "GONE");
    assertThat(view.lines().get(1).onlinePrice()).isNull();
    assertThat(view.lines().get(1).available()).isFalse();
    assertThat(view.unfulfillableItems()).containsExactly("GONE");
    assertThat(view.stacks()).isEmpty();
    assertThat(view.coupon().problem()).isEqualTo(CouponRules.BELOW_MIN);
    assertThat(view.totals().discount()).isEqualTo("0.00");
    assertThat(view.totals().merchandise()).isEqualTo("180.00");
  }

  @Test
  void checkoutAllowsCodAndInstantForAChosenPharmacy() {
    CustomerCart cart = CustomerCart.open(ACCOUNT, NOW);
    cart.payment("COD", NOW);
    cart.delivery("INSTANT", NOW);
    when(lines.findByAccountIdOrderByProductIdAsc(ACCOUNT))
        .thenReturn(
            List.of(
                CustomerCartLine.create(ACCOUNT, "M2", 1),
                CustomerCartLine.create(ACCOUNT, "M1", 1)));
    when(links.findByAccountIdOrderByPharmacyIdAsc(ACCOUNT))
        .thenReturn(List.of(CustomerCartPharmacy.create(ACCOUNT, LOW)));
    when(products.offersAt(any(), any()))
        .thenReturn(List.of(offer(LOW, "M1", "10.00"), offer(LOW, "M2", "10.00")));
    Pharmacy low = pharmacy(LOW, "Low");
    when(pharmacies.findAllById(any())).thenReturn(List.of(low));
    when(addresses.findByAccountIdAndSelectedTrue(ACCOUNT))
        .thenReturn(Optional.of(mock(DeliveryAddress.class)));
    when(catalog.many(any()))
        .thenReturn(
            new PublicProducts(
                List.of(drug("M1", null, false, null), drug("M2", null, false, null)),
                List.of(),
                List.of()));

    Cart view = quote.build(ACCOUNT, cart);

    assertThat(view.lines()).extracting(CartQuote.Line::productId).containsExactly("M1", "M2");
    assertThat(view.pharmacies().get(0).assignedProductIds()).containsExactly("M1", "M2");
    assertThat(view.pharmacies().get(0).payable()).isEqualTo("20.00");
    assertThat(view.totals().codFee()).isEqualTo("20.00");
    assertThat(view.totals().instantFee()).isEqualTo("25.00");
    assertThat(view.totals().payable()).isEqualTo("80.00");
    assertThat(view.checkoutAllowed()).isTrue();
    assertThat(view.checkoutBlockers()).isEmpty();
    assertThat(view.notice()).isNull();
    assertThat(view.selectionSource()).isEqualTo("chosen");
    assertThat(view.paymentMethod()).isEqualTo("COD");
    assertThat(view.deliveryType()).isEqualTo("INSTANT");
    verify(products).offersAt(List.of(LOW), List.of("M1", "M2"));
    verify(products, never()).offersFor(any());
  }

  private static OnlineOffer offer(UUID pharmacyId, String productId, String price) {
    return new OnlineOffer(pharmacyId, productId, new BigDecimal("100.00"), new BigDecimal(price));
  }

  private static Pharmacy pharmacy(UUID id, String name) {
    Pharmacy pharmacy = mock(Pharmacy.class);
    when(pharmacy.getId()).thenReturn(id);
    when(pharmacy.getName()).thenReturn(name);
    return pharmacy;
  }

  private static DrugPublic drug(String id, String display, boolean rx, List<String> images) {
    return new DrugPublic(
        id, "Product", display, null, null, null, null, null, null, null, null, null, null, null,
        null, null, rx, null, null, null, null, false, null, null, null, images, null, null, null,
        null, null);
  }

  private static FmcgPublic fmcg(String id, String name) {
    return new FmcgPublic(
        id, name, null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, false, null, null, null, null, null, null);
  }
}
