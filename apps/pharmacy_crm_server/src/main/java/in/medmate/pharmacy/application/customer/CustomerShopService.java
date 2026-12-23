package in.medmate.pharmacy.application.customer;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.customer.NearbyShops.Shop;
import in.medmate.pharmacy.domain.cart.CartRules;
import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.customer.ShopRules;
import in.medmate.pharmacy.domain.customer.ShopRules.Hit;
import in.medmate.pharmacy.domain.customer.ShopRules.Page;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerShopService {

  private final DeliveryAddressRepository addresses;
  private final PharmacyRepository pharmacies;
  private final NearbyShops shops;
  private final InventoryProductRepository products;
  private final CatalogProductService catalog;
  private final AppClock clock;

  public CustomerShopService(
      DeliveryAddressRepository addresses,
      PharmacyRepository pharmacies,
      NearbyShops shops,
      InventoryProductRepository products,
      CatalogProductService catalog,
      AppClock clock) {
    this.addresses = addresses;
    this.pharmacies = pharmacies;
    this.shops = shops;
    this.products = products;
    this.catalog = catalog;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public NearbyList nearby() {
    DeliveryAddress selected = addresses.findByAccountIdAndSelectedTrue(customer()).orElse(null);
    if (selected == null) {
      return new NearbyList(List.of());
    }
    List<NearbyPharmacy> rows = new ArrayList<>();
    for (Shop shop : shops.around(selected)) {
      Hit hit = shop.place();
      rows.add(
          new NearbyPharmacy(
              hit.id(),
              hit.name(),
              hit.address(),
              hit.city(),
              hit.latitude(),
              hit.longitude(),
              hit.distanceKm(),
              hit.acceptOnlineOrders(),
              shop.hours().closed(),
              shop.hours().closesOn(),
              shop.hours().opensAt(),
              shop.hours().allHours()));
    }
    return new NearbyList(rows);
  }

  @Transactional(readOnly = true)
  public Shelf shelf(UUID pharmacyId, String page, String size) {
    customer();
    Pharmacy pharmacy =
        pharmacies
            .findById(pharmacyId)
            .orElseThrow(() -> ApiException.notFound(ShopRules.PHARMACY));
    if (!"approved".equals(pharmacy.getVerificationStatus())
        || !pharmacy.isAcceptOnlineOrders()
        || pharmacies.blocked(pharmacyId)) {
      throw ApiException.notFound(ShopRules.PHARMACY);
    }
    Page query = CustomerBodies.check(() -> ShopRules.page(page, size));
    // shortcut: images live in the catalog database, sort the full online list in memory until the
    // shelf query can join them
    List<InventoryProduct> listed =
        new ArrayList<>(
            products.shelf(pharmacyId, clock.month().toString(), Pageable.unpaged()).getContent());
    if (listed.isEmpty()) {
      return new Shelf(List.of(), query.page(), query.size(), 0);
    }
    Map<String, DrugPublic> drugs = new HashMap<>();
    Map<String, FmcgPublic> goods = new HashMap<>();
    index(catalogRows(listed), drugs, goods);
    listed.sort(
        (left, right) ->
            ShopRules.shelf(
                pictured(left, drugs, goods),
                label(left, drugs, goods),
                left.getProductId(),
                pictured(right, drugs, goods),
                label(right, drugs, goods),
                right.getProductId()));
    int from = (query.page() - 1) * query.size();
    List<Item> items = new ArrayList<>();
    if (from < listed.size()) {
      int to = Math.min(from + query.size(), listed.size());
      for (InventoryProduct product : listed.subList(from, to)) {
        items.add(item(product, drugs, goods));
      }
    }
    return new Shelf(items, query.page(), query.size(), listed.size());
  }

  public record NearbyPharmacy(
      UUID pharmacyId,
      String name,
      String address,
      String city,
      double latitude,
      double longitude,
      BigDecimal distanceKm,
      boolean acceptOnlineOrders,
      boolean closed,
      String closesOn,
      Instant opensAt,
      boolean openAllHours) {}

  public record NearbyList(List<NearbyPharmacy> pharmacies) {}

  public record Item(
      String productId,
      String name,
      String displayName,
      String pack,
      boolean rxRequired,
      String onlineMrp,
      String onlinePrice,
      String category,
      String image) {}

  public record Shelf(List<Item> items, int page, int size, long total) {}

  private static void index(
      PublicProducts found, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    for (DrugPublic drug : found.drug()) {
      drugs.put(drug.productId(), drug);
    }
    for (FmcgPublic row : found.fmcg()) {
      goods.put(row.productId(), row);
    }
  }

  private static Item item(
      InventoryProduct product, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    DrugPublic drug = drugs.get(product.getProductId());
    FmcgPublic row = goods.get(product.getProductId());
    String displayName = null;
    String pack = product.getPack();
    boolean rx = product.isPrescriptionRequired();
    String category = "Other";
    String image = null;
    if (drug != null) {
      displayName = drug.displayName();
      pack = drug.pack();
      rx = drug.prescriptionRequired();
      category = first(drug.categories(), category);
      image = first(drug.images(), null);
    } else if (row != null) {
      displayName = row.displayName();
      pack = row.pack();
      rx = false;
      category = first(row.categories(), category);
      image = first(row.images(), null);
    }
    return new Item(
        product.getProductId(),
        label(product, drugs, goods),
        displayName,
        pack,
        rx,
        ShopRules.money(product.getOnlineMrp()),
        ShopRules.money(product.getOnlinePrice()),
        category,
        image);
  }

  private static String first(List<String> values, String fallback) {
    if (values == null) {
      return fallback;
    }
    for (String value : values) {
      if (value != null && !value.isBlank()) {
        return value.trim();
      }
    }
    return fallback;
  }

  private static String label(
      InventoryProduct product, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    DrugPublic drug = drugs.get(product.getProductId());
    FmcgPublic row = goods.get(product.getProductId());
    String catalogName = null;
    String displayName = null;
    if (drug != null) {
      catalogName = drug.productName();
      displayName = drug.displayName();
    } else if (row != null) {
      catalogName = row.productName();
      displayName = row.displayName();
    }
    return ShopRules.label(catalogName, displayName, product.getName());
  }

  private static boolean pictured(
      InventoryProduct product, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    DrugPublic drug = drugs.get(product.getProductId());
    if (drug != null) {
      return CartRules.image(drug.images()) != null;
    }
    FmcgPublic row = goods.get(product.getProductId());
    return row != null && CartRules.image(row.images()) != null;
  }

  private PublicProducts catalogRows(List<InventoryProduct> products) {
    List<String> ids = new ArrayList<>();
    for (InventoryProduct product : products) {
      ids.add(product.getProductId());
    }
    List<DrugPublic> drugs = new ArrayList<>();
    List<FmcgPublic> goods = new ArrayList<>();
    for (int start = 0; start < ids.size(); start += CatalogRules.IDS_CAP) {
      int end = Math.min(start + CatalogRules.IDS_CAP, ids.size());
      PublicProducts found = catalog.many(String.join(",", ids.subList(start, end)));
      if (found.drug() != null) {
        drugs.addAll(found.drug());
      }
      if (found.fmcg() != null) {
        goods.addAll(found.fmcg());
      }
    }
    return new PublicProducts(drugs, goods, List.of());
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
