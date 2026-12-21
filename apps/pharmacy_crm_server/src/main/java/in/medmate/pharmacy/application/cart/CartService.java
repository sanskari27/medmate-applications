package in.medmate.pharmacy.application.cart;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartQuote.Line;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.domain.cart.CartRules;
import in.medmate.pharmacy.domain.cart.CartRules.Item;
import in.medmate.pharmacy.domain.cart.CustomerCart;
import in.medmate.pharmacy.domain.cart.CustomerCartLine;
import in.medmate.pharmacy.domain.cart.CustomerCartPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.persistence.cart.CustomerCartLineRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartPharmacyRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

  private static final ObjectMapper JSON =
      new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final CustomerCartRepository carts;
  private final CustomerCartLineRepository lines;
  private final CustomerCartPharmacyRepository links;
  private final PharmacyRepository pharmacies;
  private final CatalogProductService catalog;
  private final InventoryProductRepository stock;
  private final PrescriptionUploadRepository uploads;
  private final CouponService coupons;
  private final CartQuote quote;
  private final AppClock clock;

  public CartService(
      CustomerCartRepository carts,
      CustomerCartLineRepository lines,
      CustomerCartPharmacyRepository links,
      PharmacyRepository pharmacies,
      CatalogProductService catalog,
      InventoryProductRepository stock,
      PrescriptionUploadRepository uploads,
      CouponService coupons,
      CartQuote quote,
      AppClock clock) {
    this.carts = carts;
    this.lines = lines;
    this.links = links;
    this.pharmacies = pharmacies;
    this.catalog = catalog;
    this.stock = stock;
    this.uploads = uploads;
    this.coupons = coupons;
    this.quote = quote;
    this.clock = clock;
  }

  @Transactional
  public void clear(UUID accountId) {
    lines.deleteAll(lines.findByAccountIdOrderByProductIdAsc(accountId));
    links.deleteAll(links.findByAccountIdOrderByPharmacyIdAsc(accountId));
    CustomerCart row = carts.findById(accountId).orElse(null);
    if (row != null) {
      row.clear(clock.instant());
      carts.save(row);
    }
  }

  @Transactional(readOnly = true)
  public Cart get() {
    UUID accountId = customer();
    return quote.build(accountId, carts.findById(accountId).orElse(null));
  }

  @Transactional
  public Cart addLines(List<Item> items, UUID prescriptionUploadId) {
    UUID accountId = customer();
    CustomerCart cart = locked(accountId);
    long count = lines.countByAccountId(accountId);
    for (Item item : items) {
      requireProduct(item.productId());
      CustomerCartLine existing =
          lines.findByAccountIdAndProductId(accountId, item.productId()).orElse(null);
      if (existing == null) {
        long size = count;
        check(() -> room(size, false));
        lines.save(CustomerCartLine.create(accountId, item.productId(), item.qty()));
        count = count + 1;
      } else {
        existing.qty(CartRules.merged(existing.getQty(), item.qty()));
      }
    }
    lines.flush();
    if (prescriptionUploadId != null) {
      cart.prescription(prescriptionUploadId, clock.instant());
    }
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart saveLine(JsonNode body) {
    UUID accountId = customer();
    Item item = check(() -> CartRules.line(fields(body, CartRules.PRODUCT)));
    requireProduct(item.productId());
    CustomerCart cart = locked(accountId);
    CustomerCartLine existing =
        lines.findByAccountIdAndProductId(accountId, item.productId()).orElse(null);
    check(() -> room(lines.countByAccountId(accountId), existing != null));
    if (existing == null) {
      lines.save(CustomerCartLine.create(accountId, item.productId(), item.qty()));
    } else {
      existing.qty(item.qty());
    }
    lines.flush();
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart deleteLine(String productId) {
    UUID accountId = customer();
    String id = CartRules.productKey(productId);
    CustomerCart cart = carts.lock(accountId).orElse(null);
    if (cart != null) {
      lines.deleteByAccountIdAndProductId(accountId, id);
      lines.flush();
    }
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart savePharmacies(JsonNode body) {
    UUID accountId = customer();
    List<UUID> ids =
        check(() -> CartRules.pharmacies(fields(body, CartRules.CHOOSE).get("pharmacyIds")));
    if (!ids.isEmpty()) {
      check(() -> known(ids.size(), pharmacies.countByIdIn(ids)));
    }
    CustomerCart cart = locked(accountId);
    links.deleteByAccountId(accountId);
    links.flush();
    for (UUID id : ids) {
      links.save(CustomerCartPharmacy.create(accountId, id));
    }
    links.flush();
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart saveCoupon(JsonNode body) {
    UUID accountId = customer();
    String code = check(() -> CartRules.coupon(fields(body, CartRules.CODE_REQUIRED).get("code")));
    CustomerCart cart = locked(accountId);
    Cart current = quote.build(accountId, cart);
    CouponRules.Quote priced =
        coupons.quote(
            accountId,
            code,
            new BigDecimal(current.totals().merchandise()),
            CartRules.quotePharmacies(stored(accountId), assigned(current)));
    if (priced.problem() != null) {
      throw ApiException.badRequest(priced.problem());
    }
    cart.coupon(code, clock.instant());
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart deleteCoupon() {
    UUID accountId = customer();
    CustomerCart cart = locked(accountId);
    cart.coupon(null, clock.instant());
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart savePayment(JsonNode body) {
    UUID accountId = customer();
    String type =
        check(() -> CartRules.payment(fields(body, CartRules.PAYMENT_REQUIRED).get("type")));
    CustomerCart cart = locked(accountId);
    cart.payment(type, clock.instant());
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart saveDelivery(JsonNode body) {
    UUID accountId = customer();
    String type =
        check(() -> CartRules.delivery(fields(body, CartRules.DELIVERY_REQUIRED).get("type")));
    CustomerCart cart = locked(accountId);
    cart.delivery(type, clock.instant());
    return quote.build(accountId, cart);
  }

  @Transactional
  public Cart savePrescription(JsonNode body) {
    UUID accountId = customer();
    UUID uploadId =
        check(() -> CartRules.upload(fields(body, CartRules.UPLOAD).get("prescriptionUploadId")));
    uploads
        .findByIdAndAccountId(uploadId, accountId)
        .orElseThrow(() -> ApiException.notFound(PrescriptionRules.NOT_FOUND));
    CustomerCart cart = locked(accountId);
    cart.prescription(uploadId, clock.instant());
    return quote.build(accountId, cart);
  }

  private CustomerCart locked(UUID accountId) {
    CustomerCart row = carts.lock(accountId).orElse(null);
    if (row != null) {
      return row;
    }
    try {
      carts.saveAndFlush(CustomerCart.open(accountId, clock.instant()));
    } catch (DataIntegrityViolationException exception) {
      return carts.lock(accountId).orElseThrow(() -> exception);
    }
    return carts.lock(accountId).orElseThrow();
  }

  private void requireProduct(String productId) {
    PublicProducts found = catalog.many(productId);
    if (found.missing().contains(productId) && !stock.existsByProductId(productId)) {
      throw ApiException.badRequest(CartRules.NOT_FOUND);
    }
  }

  private List<UUID> stored(UUID accountId) {
    List<UUID> ids = new ArrayList<>();
    for (CustomerCartPharmacy link : links.findByAccountIdOrderByPharmacyIdAsc(accountId)) {
      ids.add(link.getPharmacyId());
    }
    return ids;
  }

  private static List<UUID> assigned(Cart current) {
    List<UUID> ids = new ArrayList<>();
    for (Line line : current.lines()) {
      if (line.assignedPharmacyId() != null) {
        ids.add(line.assignedPharmacyId());
      }
    }
    return ids;
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }

  private static Map<String, Object> fields(JsonNode body, String message) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw ApiException.badRequest(message);
    }
    return JSON.convertValue(body, MAP);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (CartRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static Void room(long lines, boolean replacing) {
    CartRules.room(lines, replacing);
    return null;
  }

  private static Void known(int requested, long found) {
    CartRules.known(requested, found);
    return null;
  }
}
