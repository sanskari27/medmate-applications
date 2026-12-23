package in.medmate.pharmacy.application.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartQuote.Line;
import in.medmate.pharmacy.application.cart.CartQuote.Prescription;
import in.medmate.pharmacy.application.cart.CartQuote.Totals;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.domain.cart.CartRules;
import in.medmate.pharmacy.domain.cart.CustomerCart;
import in.medmate.pharmacy.domain.cart.CustomerCartLine;
import in.medmate.pharmacy.domain.cart.CustomerCartPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.persistence.cart.CustomerCartLineRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartPharmacyRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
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
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CartServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final CustomerCartRepository carts = mock(CustomerCartRepository.class);
  private final CustomerCartLineRepository lines = mock(CustomerCartLineRepository.class);
  private final CustomerCartPharmacyRepository links = mock(CustomerCartPharmacyRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final CatalogProductService catalog = mock(CatalogProductService.class);
  private final InventoryProductRepository stock = mock(InventoryProductRepository.class);
  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final CouponService coupons = mock(CouponService.class);
  private final CartQuote quote = mock(CartQuote.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CartService service =
      new CartService(
          carts, lines, links, pharmacies, catalog, stock, uploads, coupons, quote, clock);
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private final UUID pharmacyId = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private final CustomerCart cart = CustomerCart.open(accountId, NOW);
  private final Cart view = view("0.00", List.of());

  @BeforeEach
  void stubs() {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    lenient()
        .when(catalog.many(any()))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of()));
    lenient().when(quote.build(any(), nullable(CustomerCart.class))).thenReturn(view);
    lenient().when(lines.findByAccountIdAndProductId(any(), any())).thenReturn(Optional.empty());
    lenient().when(lines.countByAccountId(any())).thenReturn(0L);
    lenient().when(lines.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    lenient().when(carts.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    lenient().when(carts.lock(accountId)).thenReturn(Optional.of(cart));
    lenient().when(links.findByAccountIdOrderByPharmacyIdAsc(accountId)).thenReturn(List.of());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void customerIsRequired() {
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage("Sign in to continue.");
    CurrentPrincipal.set(new Principal(accountId, AccountKind.PHARMACY_OWNER, pharmacyId));
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage("This action is not allowed.");
  }

  @Test
  void getDoesNotCreateACart() {
    when(carts.findById(accountId)).thenReturn(Optional.empty());
    assertThat(service.get()).isSameAs(view);
    verify(carts, never()).saveAndFlush(any());

    when(carts.findById(accountId)).thenReturn(Optional.of(cart));
    assertThat(service.get()).isSameAs(view);
    verify(quote).build(accountId, cart);
  }

  @Test
  void saveLineInsertsAndReplaces() throws Exception {
    when(carts.lock(accountId)).thenReturn(Optional.empty(), Optional.of(cart));
    service.saveLine(JSON.readTree("{\"productId\":\" CART1 \",\"qty\":2}"));
    verify(lines).save(any(CustomerCartLine.class));

    CustomerCartLine existing = CustomerCartLine.create(accountId, "CART1", 1);
    when(carts.lock(accountId)).thenReturn(Optional.of(cart));
    when(lines.findByAccountIdAndProductId(accountId, "CART1")).thenReturn(Optional.of(existing));
    when(lines.countByAccountId(accountId)).thenReturn(50L);
    service.saveLine(JSON.readTree("{\"productId\":\"CART1\",\"qty\":4}"));
    assertThat(existing.getQty()).isEqualTo(4);
    verify(lines, times(1)).save(any());
  }

  @Test
  void fullCartAndMissingProductDoNotInsert() throws Exception {
    when(catalog.many("MISSING"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("MISSING")));
    assertThatThrownBy(
            () -> service.saveLine(JSON.readTree("{\"productId\":\"MISSING\",\"qty\":1}")))
        .hasMessage(CartRules.NOT_FOUND);
    verify(carts, never()).lock(any());

    when(lines.countByAccountId(accountId)).thenReturn(50L);
    assertThatThrownBy(() -> service.saveLine(JSON.readTree("{\"productId\":\"NEW\",\"qty\":1}")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CartRules.FULL);
    verify(lines, never()).save(any());
  }

  @Test
  void lineBodiesAndCartInsertRaces() throws Exception {
    assertThatThrownBy(() -> service.saveLine(null)).hasMessage(CartRules.PRODUCT);
    assertThatThrownBy(() -> service.saveLine(NullNode.getInstance()))
        .hasMessage(CartRules.PRODUCT);
    assertThatThrownBy(() -> service.saveLine(JSON.readTree("[]"))).hasMessage(CartRules.PRODUCT);
    assertThatThrownBy(
            () -> service.saveLine(JSON.readTree("{\"productId\":\"CART1\",\"qty\":1.5}")))
        .hasMessage(CartRules.QTY_WHOLE);

    when(carts.lock(accountId)).thenReturn(Optional.empty(), Optional.of(cart));
    doThrow(new DataIntegrityViolationException("duplicate")).when(carts).saveAndFlush(any());
    service.saveLine(JSON.readTree("{\"productId\":\"CART1\",\"qty\":1}"));

    when(carts.lock(accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.saveLine(JSON.readTree("{\"productId\":\"CART1\",\"qty\":1}")))
        .isInstanceOf(DataIntegrityViolationException.class);

    doAnswer(invocation -> invocation.getArgument(0)).when(carts).saveAndFlush(any());
    assertThatThrownBy(() -> service.saveLine(JSON.readTree("{\"productId\":\"CART1\",\"qty\":1}")))
        .isInstanceOf(NoSuchElementException.class);
  }

  @Test
  void deleteLineTrimsAndIgnoresAMissingCart() {
    when(carts.lock(accountId)).thenReturn(Optional.empty());
    service.deleteLine(" CART1 ");
    verify(lines, never()).deleteByAccountIdAndProductId(any(), any());

    when(carts.lock(accountId)).thenReturn(Optional.of(cart));
    service.deleteLine(" CART1 ");
    verify(lines).deleteByAccountIdAndProductId(accountId, "CART1");
    service.deleteLine(null);
    verify(lines).deleteByAccountIdAndProductId(accountId, "");
  }

  @Test
  void unknownPharmacyIsRejectedBeforeInsert() throws Exception {
    assertThatThrownBy(
            () ->
                service.savePharmacies(
                    JSON.readTree("{\"pharmacyIds\":[\"" + UUID.randomUUID() + "\"]}")))
        .isInstanceOf(ApiException.class)
        .hasMessage(CartRules.PHARMACY);
    verify(links, never()).save(any());
    verify(carts, never()).lock(any());
    verify(pharmacies, times(1)).countByIdIn(any());

    assertThatThrownBy(() -> service.savePharmacies(JSON.readTree("{\"pharmacyIds\":[1]}")))
        .hasMessage(CartRules.PHARMACY_INVALID);
    verify(pharmacies, times(1)).countByIdIn(any());

    service.savePharmacies(JSON.readTree("{\"pharmacyIds\":[]}"));
    verify(links, never()).save(any());
    verify(links).deleteByAccountId(accountId);

    when(pharmacies.countByIdIn(any())).thenReturn(1L);
    service.savePharmacies(
        JSON.readTree("{\"pharmacyIds\":[\"" + pharmacyId + "\",\"" + pharmacyId + "\"]}"));
    verify(links, times(1)).save(any());
  }

  @Test
  void couponProblemIsNotStored() throws Exception {
    Cart priced =
        view(
            "180.00",
            List.of(
                new Line(
                    "CART1", "Crocin", null, 2, null, null, null, null, false, false, List.of())));
    when(quote.build(any(), nullable(CustomerCart.class))).thenReturn(priced);
    when(coupons.quote(any(), any(), any(), any()))
        .thenReturn(new CouponRules.Quote(null, null, null, CouponRules.BELOW_MIN));

    assertThatThrownBy(() -> service.saveCoupon(JSON.readTree("{\"code\":\"save50\"}")))
        .hasMessage(CouponRules.BELOW_MIN);
    assertThat(cart.getCouponCode()).isNull();
    verify(coupons, never()).redeem(any(), any(), any(), any());

    UUID assigned = UUID.fromString("00000000-0000-4000-8000-000000000009");
    Cart chosen =
        view(
            "180.00",
            List.of(
                new Line(
                    "CART1", "Crocin", null, 2, assigned, "100.00", "90.00", "180.00", true, false,
                    List.of())));
    when(quote.build(any(), nullable(CustomerCart.class))).thenReturn(chosen);
    when(coupons.quote(
            eq(accountId), eq("SAVE50"), eq(new BigDecimal("180.00")), eq(List.of(assigned))))
        .thenReturn(
            new CouponRules.Quote(
                new BigDecimal("180.00"), new BigDecimal("50.00"), new BigDecimal("130.00"), null));
    service.saveCoupon(JSON.readTree("{\"code\":\"save50\"}"));
    assertThat(cart.getCouponCode()).isEqualTo("SAVE50");

    CustomerCartPharmacy link = CustomerCartPharmacy.create(accountId, pharmacyId);
    when(links.findByAccountIdOrderByPharmacyIdAsc(accountId)).thenReturn(List.of(link));
    when(coupons.quote(
            eq(accountId), eq("SAVE50"), eq(new BigDecimal("180.00")), eq(List.of(pharmacyId))))
        .thenReturn(
            new CouponRules.Quote(
                new BigDecimal("180.00"), new BigDecimal("50.00"), new BigDecimal("130.00"), null));
    cart.coupon(null, NOW);
    service.saveCoupon(JSON.readTree("{\"code\":\"SAVE50\"}"));
    assertThat(link.getPharmacyId()).isEqualTo(pharmacyId);
    assertThat(cart.getCouponCode()).isEqualTo("SAVE50");
  }

  @Test
  void addLinesMergesQtyAndAttachesAnUpload() throws Exception {
    service.addLines(List.of(new CartRules.Item("CART1", 2)), null);
    assertThat(cart.getPrescriptionUploadId()).isNull();
    when(lines.findByAccountIdAndProductId(accountId, "CART1"))
        .thenReturn(Optional.of(CustomerCartLine.create(accountId, "CART1", 98)));
    UUID uploadId = UUID.randomUUID();
    service.addLines(
        List.of(new CartRules.Item("CART1", 5), new CartRules.Item("CART2", 1)), uploadId);
    assertThat(cart.getPrescriptionUploadId()).isEqualTo(uploadId);
    when(lines.countByAccountId(accountId)).thenReturn(50L);
    when(lines.findByAccountIdAndProductId(accountId, "CART3")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.addLines(List.of(new CartRules.Item("CART3", 1)), null))
        .hasMessage(CartRules.FULL);
    when(lines.countByAccountId(accountId)).thenReturn(0L);
    when(catalog.many("MISSING"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("MISSING")));
    assertThatThrownBy(() -> service.addLines(List.of(new CartRules.Item("MISSING", 1)), null))
        .hasMessage(CartRules.NOT_FOUND);
    when(catalog.many("DESK-BAND"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("DESK-BAND")));
    when(stock.existsByProductId("DESK-BAND")).thenReturn(true);
    service.addLines(List.of(new CartRules.Item("DESK-BAND", 1)), null);
    verify(lines, atLeastOnce()).save(any(CustomerCartLine.class));
  }

  @Test
  void savePrescriptionAttachesAnOwnedUpload() throws Exception {
    UUID uploadId = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    when(uploads.findByIdAndAccountId(uploadId, accountId))
        .thenReturn(Optional.of(mock(PrescriptionUpload.class)));
    service.savePrescription(JSON.readTree("{\"prescriptionUploadId\":\"" + uploadId + "\"}"));
    assertThat(cart.getPrescriptionUploadId()).isEqualTo(uploadId);

    when(uploads.findByIdAndAccountId(uploadId, accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.savePrescription(
                    JSON.readTree("{\"prescriptionUploadId\":\"" + uploadId + "\"}")))
        .hasMessage(PrescriptionRules.NOT_FOUND);
    assertThatThrownBy(() -> service.savePrescription(JSON.readTree("{}")))
        .hasMessage(CartRules.UPLOAD);
  }

  @Test
  void paymentAndDelivery() throws Exception {
    service.savePayment(JSON.readTree("{\"type\":\"cod\"}"));
    assertThat(cart.getPaymentMethod()).isEqualTo("COD");
    service.saveDelivery(JSON.readTree("{\"type\":\"instant\"}"));
    assertThat(cart.getDeliveryType()).isEqualTo("INSTANT");
    service.deleteCoupon();
    assertThat(cart.getCouponCode()).isNull();
    assertThatThrownBy(() -> service.savePayment(JSON.readTree("{\"type\":\"wallet\"}")))
        .hasMessage(CartRules.PAYMENT);
    assertThatThrownBy(() -> service.saveDelivery(JSON.readTree("{\"type\":\"express\"}")))
        .hasMessage(CartRules.DELIVERY);
    assertThat(cart.getPaymentMethod()).isEqualTo("COD");
  }

  @Test
  void clearResetsACartAndIgnoresAMissingOne() {
    when(lines.findByAccountIdOrderByProductIdAsc(accountId)).thenReturn(List.of());
    when(links.findByAccountIdOrderByPharmacyIdAsc(accountId)).thenReturn(List.of());
    when(carts.findById(accountId)).thenReturn(Optional.empty());
    service.clear(accountId);
    verify(carts, never()).save(any());
    cart.coupon("SAVE10", NOW);
    cart.payment("COD", NOW);
    when(carts.findById(accountId)).thenReturn(Optional.of(cart));
    service.clear(accountId);
    assertThat(cart.getCouponCode()).isNull();
    assertThat(cart.getPaymentMethod()).isNull();
    verify(carts).save(cart);
  }

  private static Cart view(String merchandise, List<Line> lines) {
    return new Cart(
        lines,
        List.of(),
        List.of(),
        List.of(),
        null,
        new Prescription(false, List.of()),
        new Totals(
            "INR",
            merchandise,
            "0.00",
            "0.00",
            "0.00",
            "0.00",
            "0.00",
            "0.00",
            "0.00",
            merchandise),
        List.of(),
        List.of(),
        "recommended",
        null,
        false,
        List.of(),
        null,
        null,
        null,
        null);
  }
}
