package in.medmate.pharmacy.application.cart;

import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.domain.cart.CartRules;
import in.medmate.pharmacy.domain.cart.CartRules.Group;
import in.medmate.pharmacy.domain.cart.CartRules.Offer;
import in.medmate.pharmacy.domain.cart.CartRules.StackMoney;
import in.medmate.pharmacy.domain.cart.CustomerCart;
import in.medmate.pharmacy.domain.cart.CustomerCartLine;
import in.medmate.pharmacy.domain.cart.CustomerCartPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.stock.OnlineOffer;
import in.medmate.pharmacy.persistence.cart.CustomerCartLineRepository;
import in.medmate.pharmacy.persistence.cart.CustomerCartPharmacyRepository;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CartQuote {

  private static final BigDecimal ZERO = new BigDecimal("0.00");

  private final CustomerCartLineRepository lines;
  private final CustomerCartPharmacyRepository links;
  private final InventoryProductRepository products;
  private final PharmacyRepository pharmacies;
  private final DeliveryAddressRepository addresses;
  private final CatalogProductService catalog;
  private final CouponService coupons;
  private final PrescriptionStatus prescriptions;
  private final CartFees fees;

  public CartQuote(
      CustomerCartLineRepository lines,
      CustomerCartPharmacyRepository links,
      InventoryProductRepository products,
      PharmacyRepository pharmacies,
      DeliveryAddressRepository addresses,
      CatalogProductService catalog,
      CouponService coupons,
      PrescriptionStatus prescriptions,
      CartFees fees) {
    this.lines = lines;
    this.links = links;
    this.products = products;
    this.pharmacies = pharmacies;
    this.addresses = addresses;
    this.catalog = catalog;
    this.coupons = coupons;
    this.prescriptions = prescriptions;
    this.fees = fees;
  }

  public Cart build(UUID accountId, CustomerCart cart) {
    List<CustomerCartLine> stored = stored(accountId, cart);
    List<UUID> chosen = chosen(accountId, cart);
    List<OnlineOffer> stock = offers(chosen, stored);
    Map<UUID, String> names = names(stock);
    PublicProducts found = stored.isEmpty() ? null : catalog.many(ids(stored));
    Map<String, List<Offer>> byProduct = offersByProduct(stock, names);
    List<Priced> priced = new ArrayList<>();
    List<String> unfulfillable = new ArrayList<>();
    BigDecimal merchandise = ZERO;
    for (CustomerCartLine line : stored) {
      CatalogFact fact = fact(line.getProductId(), found);
      List<Offer> options = byProduct.getOrDefault(line.getProductId(), List.of());
      Offer assigned = CartRules.pick(options);
      BigDecimal total =
          assigned == null ? null : CartRules.lineTotal(assigned.price(), line.getQty());
      if (total == null) {
        unfulfillable.add(line.getProductId());
      } else {
        merchandise = merchandise.add(total);
      }
      priced.add(
          new Priced(
              line.getProductId(),
              fact.name(),
              fact.image(),
              line.getQty(),
              assigned,
              total,
              fact.rx(),
              alternatives(options)));
    }
    List<UUID> assignedIds = new ArrayList<>();
    for (Priced line : priced) {
      if (line.pharmacyId() != null) {
        assignedIds.add(line.pharmacyId());
      }
    }
    String code = cart == null ? null : cart.getCouponCode();
    String problem = null;
    BigDecimal quoted = null;
    if (code != null) {
      CouponRules.Quote result =
          coupons.quote(
              accountId, code, merchandise, CartRules.quotePharmacies(chosen, assignedIds));
      problem = result.problem();
      quoted = result.discount();
    }
    BigDecimal discount = CartRules.once(problem == null ? quoted : null, merchandise);
    boolean complete = !priced.isEmpty() && unfulfillable.isEmpty();
    QuoteShops built = complete ? shops(priced, names, discount) : new QuoteShops(List.of(), ZERO);
    String status = CartRules.rxStatus(prescriptions.of(accountId, upload(cart)));
    List<RxItem> rx = new ArrayList<>();
    for (Priced line : priced) {
      if (line.rx()) {
        rx.add(new RxItem(line.productId(), status));
      }
    }
    boolean address = addresses.findByAccountIdAndSelectedTrue(accountId).isPresent();
    String payment = cart == null ? null : cart.getPaymentMethod();
    String delivery = cart == null ? null : cart.getDeliveryType();
    boolean goods = merchandise.signum() > 0;
    // shortcut: distance delivery stays 0 until checkout prices the ride
    BigDecimal handling = CartRules.applied(fees.handling(), goods);
    BigDecimal platform = CartRules.applied(fees.platform(), goods);
    BigDecimal tax = CartRules.applied(fees.tax(), goods);
    BigDecimal cod = CartRules.applied(fees.cod(), goods && "COD".equals(payment));
    BigDecimal instant = CartRules.applied(fees.instant(), goods && "INSTANT".equals(delivery));
    BigDecimal payable =
        merchandise.subtract(discount).add(handling).add(platform).add(tax).add(cod).add(instant);
    List<String> blockers =
        CartRules.blockers(
            priced.isEmpty(),
            address,
            complete,
            payment != null,
            delivery != null,
            CartRules.prescriptionBlocks(!rx.isEmpty(), status));
    return new Cart(
        views(priced),
        stacks(built),
        List.copyOf(unfulfillable),
        built.lines(),
        code == null ? null : new CouponQuote(code, problem),
        new Prescription(!rx.isEmpty(), List.copyOf(rx)),
        new Totals(
            CartRules.CURRENCY,
            CartRules.money(merchandise),
            CartRules.money(ZERO),
            CartRules.money(discount),
            CartRules.money(tax),
            CartRules.money(platform),
            CartRules.money(handling),
            CartRules.money(cod),
            CartRules.money(instant),
            CartRules.money(payable)),
        payments(),
        deliveries(),
        source(chosen, assignedIds),
        address ? null : CartRules.NOTICE,
        blockers.isEmpty(),
        blockers,
        payment,
        delivery,
        upload(cart));
  }

  public record Cart(
      List<Line> lines,
      List<Stack> stacks,
      List<String> unfulfillableItems,
      List<PharmacyLine> pharmacies,
      CouponQuote coupon,
      Prescription prescription,
      Totals totals,
      List<PayMethod> paymentMethods,
      List<ShipMethod> deliveryTypes,
      String selectionSource,
      String notice,
      boolean checkoutAllowed,
      List<String> checkoutBlockers,
      String paymentMethod,
      String deliveryType,
      UUID prescriptionUploadId) {}

  public record Line(
      String productId,
      String name,
      String image,
      int qty,
      UUID assignedPharmacyId,
      String onlineMrp,
      String onlinePrice,
      String lineTotal,
      boolean available,
      boolean requiresPrescription,
      List<Alternative> alternatives) {}

  public record Alternative(
      UUID pharmacyId, String pharmacyName, String onlineMrp, String onlinePrice) {}

  public record Stack(
      int rank,
      int pharmacyCount,
      List<PharmacyLine> pharmacies,
      String estimatedTotal,
      boolean selected) {}

  public record PharmacyLine(
      UUID pharmacyId,
      String name,
      List<String> assignedProductIds,
      String merchandise,
      String discount,
      String payable) {}

  public record CouponQuote(String code, String problem) {}

  public record Prescription(boolean required, List<RxItem> items) {}

  public record RxItem(String itemId, String status) {}

  public record Totals(
      String currency,
      String merchandise,
      String delivery,
      String discount,
      String taxTotal,
      String platformFee,
      String handlingFee,
      String codFee,
      String instantFee,
      String payable) {}

  public record PayMethod(String type, boolean enabled, String reason) {}

  public record ShipMethod(String type, boolean enabled, String fee, String reason) {}

  private List<CustomerCartLine> stored(UUID accountId, CustomerCart cart) {
    if (cart == null) {
      return List.of();
    }
    List<CustomerCartLine> stored =
        new ArrayList<>(lines.findByAccountIdOrderByProductIdAsc(accountId));
    stored.sort(Comparator.comparing(CustomerCartLine::getProductId));
    return stored;
  }

  private List<UUID> chosen(UUID accountId, CustomerCart cart) {
    if (cart == null) {
      return List.of();
    }
    List<UUID> ids = new ArrayList<>();
    for (CustomerCartPharmacy link : links.findByAccountIdOrderByPharmacyIdAsc(accountId)) {
      ids.add(link.getPharmacyId());
    }
    return ids;
  }

  private List<OnlineOffer> offers(List<UUID> chosen, List<CustomerCartLine> stored) {
    if (stored.isEmpty()) {
      return List.of();
    }
    List<String> productIds = new ArrayList<>();
    for (CustomerCartLine line : stored) {
      productIds.add(line.getProductId());
    }
    if (chosen.isEmpty()) {
      return products.offersFor(productIds);
    }
    return products.offersAt(chosen, productIds);
  }

  private Map<UUID, String> names(List<OnlineOffer> stock) {
    Map<UUID, String> names = new HashMap<>();
    if (stock.isEmpty()) {
      return names;
    }
    List<UUID> ids = new ArrayList<>();
    for (OnlineOffer offer : stock) {
      ids.add(offer.pharmacyId());
    }
    for (Pharmacy pharmacy : pharmacies.findAllById(ids)) {
      names.put(pharmacy.getId(), pharmacy.getName());
    }
    return names;
  }

  private static Map<String, List<Offer>> offersByProduct(
      List<OnlineOffer> stock, Map<UUID, String> names) {
    Map<String, List<Offer>> byProduct = new HashMap<>();
    for (OnlineOffer row : stock) {
      byProduct
          .computeIfAbsent(row.productId(), id -> new ArrayList<>())
          .add(
              new Offer(
                  row.pharmacyId(),
                  names.get(row.pharmacyId()),
                  row.onlineMrp(),
                  row.onlinePrice()));
    }
    return byProduct;
  }

  private static CatalogFact fact(String productId, PublicProducts found) {
    for (DrugPublic drug : found.drug()) {
      if (productId.equals(drug.productId())) {
        return new CatalogFact(
            CartRules.label(drug.displayName(), drug.productName(), productId),
            CartRules.image(drug.images()),
            drug.prescriptionRequired());
      }
    }
    for (FmcgPublic row : found.fmcg()) {
      if (productId.equals(row.productId())) {
        return new CatalogFact(
            CartRules.label(row.displayName(), row.productName(), productId),
            CartRules.image(row.images()),
            false);
      }
    }
    return new CatalogFact(productId, null, false);
  }

  private static List<Alternative> alternatives(List<Offer> offers) {
    List<Offer> sorted = new ArrayList<>(offers);
    sorted.sort(CartRules::compareOffers);
    List<Alternative> rows = new ArrayList<>();
    for (Offer offer : sorted) {
      rows.add(
          new Alternative(
              offer.pharmacyId(),
              offer.name(),
              CartRules.money(offer.mrp()),
              CartRules.money(offer.price())));
    }
    return rows;
  }

  private QuoteShops shops(List<Priced> priced, Map<UUID, String> names, BigDecimal discount) {
    Map<UUID, BigDecimal> totals = new HashMap<>();
    Map<UUID, List<String>> products = new HashMap<>();
    for (Priced line : priced) {
      totals.merge(line.pharmacyId(), line.total(), BigDecimal::add);
      products.computeIfAbsent(line.pharmacyId(), id -> new ArrayList<>()).add(line.productId());
    }
    List<UUID> ids = new ArrayList<>(totals.keySet());
    ids.sort(UUID::compareTo);
    List<Group> groups = new ArrayList<>();
    for (UUID id : ids) {
      groups.add(new Group(id, totals.get(id), List.copyOf(products.get(id))));
    }
    StackMoney money = CartRules.stack(groups, discount);
    List<PharmacyLine> shops = new ArrayList<>();
    for (int i = 0; i < groups.size(); i++) {
      Group group = groups.get(i);
      shops.add(
          new PharmacyLine(
              group.pharmacyId(),
              names.get(group.pharmacyId()),
              group.productIds(),
              CartRules.money(group.merchandise()),
              "0.00",
              CartRules.money(money.payables().get(i))));
    }
    return new QuoteShops(shops, money.estimated());
  }

  private static List<Line> views(List<Priced> priced) {
    List<Line> rows = new ArrayList<>();
    for (Priced line : priced) {
      Offer assigned = line.assigned();
      rows.add(
          new Line(
              line.productId(),
              line.name(),
              line.image(),
              line.qty(),
              line.pharmacyId(),
              assigned == null ? null : CartRules.money(assigned.mrp()),
              assigned == null ? null : CartRules.money(assigned.price()),
              assigned == null ? null : CartRules.money(line.total()),
              assigned != null,
              line.rx(),
              line.alternatives()));
    }
    return rows;
  }

  private static List<Stack> stacks(QuoteShops built) {
    if (built.lines().isEmpty()) {
      return List.of();
    }
    return List.of(
        new Stack(
            1, built.lines().size(), built.lines(), CartRules.money(built.estimated()), true));
  }

  private List<ShipMethod> deliveries() {
    return List.of(
        new ShipMethod("STANDARD", true, "0.00", null),
        new ShipMethod("INSTANT", true, CartRules.money(fees.instant()), null));
  }

  private static List<PayMethod> payments() {
    return List.of(
        new PayMethod("COD", true, null),
        new PayMethod("CARD", true, null),
        new PayMethod("UPI", true, null));
  }

  private static String source(List<UUID> chosen, List<UUID> assigned) {
    if (!assigned.isEmpty() && new HashSet<>(chosen).equals(new HashSet<>(assigned))) {
      return "chosen";
    }
    return "recommended";
  }

  private static UUID upload(CustomerCart cart) {
    if (cart == null) {
      return null;
    }
    return cart.getPrescriptionUploadId();
  }

  private static String ids(List<CustomerCartLine> lines) {
    StringBuilder out = new StringBuilder();
    for (CustomerCartLine line : lines) {
      if (!out.isEmpty()) {
        out.append(',');
      }
      out.append(line.getProductId());
    }
    return out.toString();
  }

  private record QuoteShops(List<PharmacyLine> lines, BigDecimal estimated) {}

  private record CatalogFact(String name, String image, boolean rx) {}

  private record Priced(
      String productId,
      String name,
      String image,
      int qty,
      Offer assigned,
      BigDecimal total,
      boolean rx,
      List<Alternative> alternatives) {

    UUID pharmacyId() {
      if (assigned == null) {
        return null;
      }
      return assigned.pharmacyId();
    }
  }
}
