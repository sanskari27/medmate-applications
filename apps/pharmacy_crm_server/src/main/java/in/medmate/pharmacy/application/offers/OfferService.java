package in.medmate.pharmacy.application.offers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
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
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfferService {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final OfferRepository offers;
  private final OfferCodeRepository codes;
  private final InventoryProductRepository products;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;

  public OfferService(
      OfferRepository offers,
      OfferCodeRepository codes,
      InventoryProductRepository products,
      PharmacyRepository pharmacies,
      AppClock clock) {
    this.offers = offers;
    this.codes = codes;
    this.products = products;
    this.pharmacies = pharmacies;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public OfferList list() {
    UUID pharmacyId = open(OfferRules.READ, OfferRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Set<String> ids = stocked(pharmacyId);
    List<OfferView> views = new ArrayList<>();
    for (Offer row : offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId)) {
      views.add(view(row, ids));
    }
    return new OfferList(views);
  }

  @Transactional(readOnly = true)
  public String export(String q, String status) {
    String needle = q == null ? "" : q.trim().toLowerCase();
    String chosen = status == null || status.isBlank() ? "all" : status.trim();
    List<OfferRules.OfferCsvRow> rows = new ArrayList<>();
    for (OfferView offer : list().offers()) {
      if ("active".equals(chosen) && !offer.active()) {
        continue;
      }
      if ("paused".equals(chosen) && offer.active()) {
        continue;
      }
      if (!needle.isEmpty()
          && !(offer.title() + " " + offer.code()).toLowerCase().contains(needle)) {
        continue;
      }
      rows.add(
          new OfferRules.OfferCsvRow(
              offer.title(),
              offer.code(),
              offer.type(),
              offer.value(),
              offer.scope(),
              offer.target(),
              offer.active()));
    }
    return OfferRules.csv(rows);
  }

  @Transactional
  public OfferBody create(JsonNode body) {
    Principal actor = open(OfferRules.CREATE, OfferRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Draft draft = check(() -> OfferRules.create(fields(body)));
    Set<String> ids = stocked(pharmacyId);
    requireProduct(draft, ids);
    Offer row = Offer.create(pharmacyId, nextCode(pharmacyId), draft, clock.instant());
    return new OfferBody(view(store(row, () -> offers.saveAndFlush(row)), ids));
  }

  @Transactional
  public OfferBody update(String code, JsonNode body) {
    UUID pharmacyId = open(OfferRules.UPDATE, OfferRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Offer row = find(pharmacyId, code);
    Draft draft = check(() -> OfferRules.update(fields(body), current(row)));
    Set<String> ids = stocked(pharmacyId);
    requireProduct(draft, ids);
    row.apply(draft);
    return new OfferBody(view(store(row, () -> offers.saveAndFlush(row)), ids));
  }

  @Transactional
  public void delete(String code) {
    UUID pharmacyId = open(OfferRules.DELETE, OfferRules.CANNOT_DELETE).pharmacyId();
    pharmacy(pharmacyId, true);
    offers.delete(find(pharmacyId, code));
  }

  public record OfferView(
      String id,
      String title,
      String code,
      String type,
      String value,
      String scope,
      String target,
      boolean active,
      int itemCount) {}

  public record OfferList(List<OfferView> offers) {}

  public record OfferBody(OfferView offer) {}

  private String nextCode(UUID pharmacyId) {
    OfferCode existing = codes.lock(pharmacyId).orElse(null);
    OfferCode counter;
    int number;
    if (existing == null) {
      counter = OfferCode.first(pharmacyId);
      number = counter.number();
    } else {
      counter = existing;
      number = counter.allocateNext();
    }
    store(counter, () -> codes.saveAndFlush(counter));
    return OfferRules.formatCode(number);
  }

  private Offer find(UUID pharmacyId, String code) {
    return offers
        .findByPharmacyIdAndCode(pharmacyId, code)
        .orElseThrow(() -> ApiException.notFound(OfferRules.MISSING));
  }

  private Set<String> stocked(UUID pharmacyId) {
    Set<String> ids = new HashSet<>();
    for (InventoryProduct product : products.findByPharmacyId(pharmacyId)) {
      ids.add(product.getProductId());
    }
    return ids;
  }

  private static void requireProduct(Draft draft, Set<String> ids) {
    if ("product".equals(draft.scope()) && !ids.contains(draft.productId())) {
      throw ApiException.badRequest(OfferRules.PRODUCT_MISSING);
    }
  }

  private static Draft current(Offer row) {
    return new Draft(
        row.getTitle(),
        row.getCoupon(),
        row.getDiscountType(),
        row.getDiscountValue(),
        row.getScope(),
        row.getProductId(),
        row.isActive());
  }

  private static OfferView view(Offer row, Set<String> ids) {
    return new OfferView(
        row.getCode(),
        row.getTitle(),
        row.getCoupon(),
        row.getDiscountType(),
        OfferRules.money(row.getDiscountValue()),
        row.getScope(),
        row.getProductId(),
        row.isActive(),
        OfferRules.itemCount(row.getScope(), row.getProductId(), ids));
  }

  private Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private void pharmacy(UUID pharmacyId, boolean lock) {
    Optional<Pharmacy> row =
        lock ? pharmacies.lockById(pharmacyId) : pharmacies.findById(pharmacyId);
    if (row.isEmpty()) {
      throw ApiException.notFound(OfferRules.PHARMACY_MISSING);
    }
  }

  private static Map<String, Object> fields(JsonNode body) {
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(OfferRules.NOT_OBJECT);
    }
    Map<String, Object> values = new HashMap<>(JSON.convertValue(body, MAP));
    JsonNode value = body.get("value");
    if (value != null && value.isNumber()) {
      values.put("value", value.decimalValue().toPlainString());
    }
    return values;
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (OfferRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static <T> T store(T row, Supplier<T> save) {
    try {
      return save.get();
    } catch (DataIntegrityViolationException ignored) {
      throw ApiException.conflict(OfferRules.NOT_SAVED);
    }
  }
}
