package in.medmate.pharmacy.application.offers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.offers.OfferService.OfferBody;
import in.medmate.pharmacy.application.offers.OfferService.OfferList;
import in.medmate.pharmacy.application.offers.OfferService.OfferView;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.offers.Offer;
import in.medmate.pharmacy.domain.offers.OfferCode;
import in.medmate.pharmacy.domain.offers.OfferRules;
import in.medmate.pharmacy.domain.offers.OfferRules.Draft;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.offers.OfferCodeRepository;
import in.medmate.pharmacy.persistence.offers.OfferRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class OfferServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T03:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final OfferRepository offers = mock(OfferRepository.class);
  private final OfferCodeRepository codes = mock(OfferCodeRepository.class);
  private final InventoryProductRepository products = mock(InventoryProductRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final OfferService service = new OfferService(offers, codes, products, pharmacies, clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final Map<String, Offer> saved = new HashMap<>();
  private final AtomicReference<OfferCode> counter = new AtomicReference<>();

  @BeforeEach
  void setUp() {
    saved.clear();
    counter.set(null);
    Pharmacy pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(products.findByPharmacyId(pharmacyId)).thenReturn(List.of());
    when(codes.lock(pharmacyId)).thenAnswer(invocation -> Optional.ofNullable(counter.get()));
    when(codes.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              counter.set(invocation.getArgument(0));
              return invocation.getArgument(0);
            });
    when(offers.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              Offer row = invocation.getArgument(0);
              saved.put(row.getCode(), row);
              return row;
            });
    when(offers.findByPharmacyIdAndCode(eq(pharmacyId), any()))
        .thenAnswer(invocation -> Optional.ofNullable(saved.get(invocation.getArgument(1))));
    when(offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId))
        .thenAnswer(invocation -> List.copyOf(saved.values()));
    doAnswer(
            invocation -> {
              saved.remove(invocation.getArgument(0, Offer.class).getCode());
              return null;
            })
        .when(offers)
        .delete(any());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void ownerBypassesKeysAndStaffNeedTheMatchingKey() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(), false);
    assertStatus(() -> service.list(), HttpStatus.FORBIDDEN, OfferRules.CANNOT_READ);
    assertStatus(
        () -> service.create(json(offer("all", null))),
        HttpStatus.FORBIDDEN,
        OfferRules.CANNOT_CREATE);
    assertStatus(
        () -> service.update("OFR-001", json("{}")),
        HttpStatus.FORBIDDEN,
        OfferRules.CANNOT_UPDATE);
    assertStatus(() -> service.delete("OFR-001"), HttpStatus.FORBIDDEN, OfferRules.CANNOT_DELETE);
    verify(pharmacies, never()).lockById(any());
    verify(pharmacies, never()).findById(any());
    verify(products, never()).findByPharmacyId(any());

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(OfferRules.READ), false);
    assertThat(service.list().offers()).isEmpty();
    verify(pharmacies, never()).lockById(any());
    assertStatus(
        () -> service.create(json(offer("all", null))),
        HttpStatus.FORBIDDEN,
        OfferRules.CANNOT_CREATE);

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(OfferRules.CREATE), false);
    assertThat(service.create(json(offer("all", null))).offer().id()).isEqualTo("OFR-001");
    assertStatus(
        () -> service.update("OFR-001", json("{}")),
        HttpStatus.FORBIDDEN,
        OfferRules.CANNOT_UPDATE);

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(OfferRules.UPDATE), false);
    assertThat(service.update("OFR-001", json("{}")).offer().code()).isEqualTo("NAMMA25");
    assertStatus(() -> service.delete("OFR-001"), HttpStatus.FORBIDDEN, OfferRules.CANNOT_DELETE);

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(OfferRules.DELETE), false);
    service.delete("OFR-001");
    assertThat(saved).isEmpty();
    assertStatus(() -> service.list(), HttpStatus.FORBIDDEN, OfferRules.CANNOT_READ);

    signIn(AccountKind.PHARMACY_OWNER, "pending", List.of(), false);
    assertStatus(() -> service.list(), HttpStatus.FORBIDDEN, OfferRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), true);
    assertStatus(
        () -> service.create(json(offer("all", null))),
        HttpStatus.FORBIDDEN,
        OfferRules.CANNOT_CREATE);
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            null,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    assertStatus(() -> service.delete("OFR-001"), HttpStatus.FORBIDDEN, OfferRules.CANNOT_DELETE);
  }

  @Test
  void createAssignsOfrIdsAndDoesNotReadTheLabelAtSaleTime() {
    owner();
    when(products.findByPharmacyId(pharmacyId))
        .thenReturn(List.of(product("med-a"), product("med-b")));
    OfferView created = service.create(json(offer("product", "med-a"))).offer();
    assertThat(created.id()).isEqualTo("OFR-001");
    assertThat(created.code()).isEqualTo("NAMMA25");
    assertThat(created.type()).isEqualTo("pct");
    assertThat(created.value()).isEqualTo("10.00");
    assertThat(created.scope()).isEqualTo("product");
    assertThat(created.target()).isEqualTo("med-a");
    assertThat(created.active()).isTrue();
    assertThat(created.itemCount()).isEqualTo(1);
    assertThat(created.title()).isEqualTo("Monsoon Health Sale");

    OfferView number =
        service
            .create(
                json(
                    "{\"title\":\"Ten\",\"code\":\"ten\",\"type\":\"flat\",\"value\":10,\"scope\":\"all\"}"))
            .offer();
    assertThat(number.id()).isEqualTo("OFR-002");
    assertThat(number.value()).isEqualTo("10.00");
    assertThat(number.code()).isEqualTo("TEN");
    assertThat(number.target()).isNull();
    assertThat(number.itemCount()).isEqualTo(2);
    assertThat(number.active()).isTrue();

    OfferView wide = service.create(json(offer("all", "missing"))).offer();
    assertThat(wide.id()).isEqualTo("OFR-003");
    assertThat(wide.target()).isNull();
    assertThat(wide.itemCount()).isEqualTo(2);

    assertStatus(
        () -> service.update("NAMMA25", json("{}")), HttpStatus.NOT_FOUND, OfferRules.MISSING);
    OfferView patched =
        service
            .update(
                "OFR-001",
                json(
                    "{\"title\":\"Winter Sale\",\"code\":\"winter10\",\"active\":false,\"value\":\"12.00\"}"))
            .offer();
    assertThat(patched.title()).isEqualTo("Winter Sale");
    assertThat(patched.code()).isEqualTo("WINTER10");
    assertThat(patched.active()).isFalse();
    assertThat(patched.value()).isEqualTo("12.00");
    assertThat(patched.id()).isEqualTo("OFR-001");
    assertThat(patched.target()).isEqualTo("med-a");

    service.delete("OFR-002");
    assertThat(saved).doesNotContainKey("OFR-002");
    OfferView next = service.create(json(offer("all", null))).offer();
    assertThat(next.id()).isEqualTo("OFR-004");
    assertThat(counter.get().number()).isEqualTo(4);
  }

  @Test
  void listKeepsRepositoryOrderAndCountsStock() {
    owner();
    when(products.findByPharmacyId(pharmacyId))
        .thenReturn(List.of(product("med-a"), product("med-b")));
    Offer gone =
        Offer.create(
            pharmacyId,
            "OFR-002",
            new Draft(
                "Crocin", "CROCIN5", "flat", new BigDecimal("5.00"), "product", "gone", false),
            NOW);
    Offer all =
        Offer.create(
            pharmacyId,
            "OFR-001",
            new Draft("Store", "STORE", "pct", new BigDecimal("10.00"), "all", null, true),
            NOW);
    when(offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId))
        .thenReturn(List.of(gone, all));
    OfferList page = service.list();
    assertThat(page.offers()).extracting(OfferView::id).containsExactly("OFR-002", "OFR-001");
    assertThat(page.offers().get(0).active()).isFalse();
    assertThat(page.offers().get(0).itemCount()).isZero();
    assertThat(page.offers().get(0).target()).isEqualTo("gone");
    assertThat(page.offers().get(1).itemCount()).isEqualTo(2);
    assertThat(page.offers().get(1).value()).isEqualTo("10.00");
    verify(pharmacies, never()).lockById(any());
  }

  @Test
  void rejectsBadBodiesUnknownProductsAndAMissingPharmacy() {
    owner();
    when(products.findByPharmacyId(pharmacyId)).thenReturn(List.of(product("med-a")));
    assertStatus(() -> service.create(null), HttpStatus.BAD_REQUEST, OfferRules.NOT_OBJECT);
    assertStatus(() -> service.create(json("[]")), HttpStatus.BAD_REQUEST, OfferRules.NOT_OBJECT);
    assertStatus(
        () -> service.create(json("{\"title\":\" \" }")), HttpStatus.BAD_REQUEST, OfferRules.TITLE);
    assertStatus(
        () -> service.create(json(offer("product", "missing"))),
        HttpStatus.BAD_REQUEST,
        OfferRules.PRODUCT_MISSING);
    assertStatus(
        () ->
            service.create(
                json(
                    "{\"title\":\"Sale\",\"code\":\"A\",\"type\":\"pct\",\"value\":\"101\",\"scope\":\"all\"}")),
        HttpStatus.BAD_REQUEST,
        OfferRules.PERCENT);
    verify(offers, never()).saveAndFlush(any());
    verify(codes, never()).saveAndFlush(any());

    OfferBody created = service.create(json(offer("product", "med-a")));
    assertThat(created.offer().itemCount()).isEqualTo(1);
    assertStatus(() -> service.update("OFR-009", null), HttpStatus.NOT_FOUND, OfferRules.MISSING);
    assertStatus(
        () -> service.update("OFR-001", null), HttpStatus.BAD_REQUEST, OfferRules.NOT_OBJECT);
    assertStatus(
        () -> service.update("OFR-001", json("{\"scope\":\"product\",\"target\":\"missing\"}")),
        HttpStatus.BAD_REQUEST,
        OfferRules.PRODUCT_MISSING);
    assertStatus(() -> service.delete("OFR-009"), HttpStatus.NOT_FOUND, OfferRules.MISSING);
    assertThat(saved).containsKey("OFR-001");

    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(() -> service.list(), HttpStatus.NOT_FOUND, OfferRules.PHARMACY_MISSING);
    assertStatus(
        () -> service.create(json(offer("all", null))),
        HttpStatus.NOT_FOUND,
        OfferRules.PHARMACY_MISSING);
    assertStatus(
        () -> service.update("OFR-001", json("{}")),
        HttpStatus.NOT_FOUND,
        OfferRules.PHARMACY_MISSING);
    assertStatus(
        () -> service.delete("OFR-001"), HttpStatus.NOT_FOUND, OfferRules.PHARMACY_MISSING);
  }

  @Test
  void constraintFailureIsAConflictWithoutTheSql() {
    owner();
    doThrow(new DataIntegrityViolationException("offer_percent")).when(offers).saveAndFlush(any());
    assertStatus(
        () -> service.create(json(offer("all", null))), HttpStatus.CONFLICT, OfferRules.NOT_SAVED);
    assertThat(OfferRules.NOT_SAVED).doesNotContain("offer_percent");
  }

  @Test
  void entitiesHaveAPersistenceConstructor() throws Exception {
    for (Class<?> type : List.of(Offer.class, OfferCode.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
    OfferCode first = OfferCode.first(pharmacyId);
    assertThat(first.number()).isEqualTo(1);
    assertThat(first.allocateNext()).isEqualTo(2);
    Offer row =
        Offer.create(
            pharmacyId,
            "OFR-001",
            new Draft("T", "C", "pct", new BigDecimal("10.00"), "all", null, true),
            NOW);
    row.apply(new Draft("U", "D", "flat", new BigDecimal("2.00"), "product", "med-a", false));
    assertThat(row.getTitle()).isEqualTo("U");
    assertThat(row.getCoupon()).isEqualTo("D");
    assertThat(row.getDiscountType()).isEqualTo("flat");
    assertThat(row.getDiscountValue()).isEqualByComparingTo("2.00");
    assertThat(row.getScope()).isEqualTo("product");
    assertThat(row.getProductId()).isEqualTo("med-a");
    assertThat(row.isActive()).isFalse();
    assertThat(row.getCode()).isEqualTo("OFR-001");
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), false);
  }

  private void signIn(AccountKind kind, String status, List<String> permissions, boolean disabled) {
    CurrentPrincipal.set(
        new Principal(
            accountId, kind, pharmacyId, disabled, false, status, permissions, List.of()));
  }

  private static InventoryProduct product(String id) {
    return InventoryProduct.create(
        UUID.randomUUID(), id, "Crocin", null, null, null, null, null, false, 20);
  }

  private static String offer(String scope, String target) {
    String targetJson = target == null ? "" : ",\"target\":\"" + target + "\"";
    return "{\"title\":\"Monsoon Health Sale\",\"code\":\"namma25\",\"type\":\"pct\",\"value\":\"10.00\","
        + "\"scope\":\""
        + scope
        + "\""
        + targetJson
        + ",\"active\":false}";
  }

  private static JsonNode json(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static void assertStatus(Runnable call, HttpStatus status, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(error -> ((ApiException) error).getStatus())
        .isEqualTo(status);
  }
}
