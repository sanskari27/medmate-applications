package in.medmate.pharmacy.application.customer;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.customer.ShopRules;
import in.medmate.pharmacy.domain.customer.ShopRules.Hit;
import in.medmate.pharmacy.domain.customer.ShopRules.Page;
import in.medmate.pharmacy.domain.customer.ShopRules.Place;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyPin;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerShopService {

  private final DeliveryAddressRepository addresses;
  private final PharmacyRepository pharmacies;
  private final InventoryProductRepository products;
  private final CatalogProductService catalog;

  public CustomerShopService(
      DeliveryAddressRepository addresses,
      PharmacyRepository pharmacies,
      InventoryProductRepository products,
      CatalogProductService catalog) {
    this.addresses = addresses;
    this.pharmacies = pharmacies;
    this.products = products;
    this.catalog = catalog;
  }

  @Transactional(readOnly = true)
  public NearbyList nearby() {
    DeliveryAddress selected = addresses.findByAccountIdAndSelectedTrue(customer()).orElse(null);
    if (selected == null) {
      return new NearbyList(List.of());
    }
    List<Place> places = new ArrayList<>();
    for (PharmacyPin pin : pharmacies.pins()) {
      places.add(
          new Place(
              pin.getId(),
              pin.getName(),
              pin.getAddress(),
              pin.getCity(),
              pin.getLatitude(),
              pin.getLongitude(),
              pin.isAcceptOnlineOrders()));
    }
    List<NearbyPharmacy> rows = new ArrayList<>();
    for (Hit hit : ShopRules.nearby(selected.getLatitude(), selected.getLongitude(), places)) {
      rows.add(
          new NearbyPharmacy(
              hit.id(),
              hit.name(),
              hit.address(),
              hit.city(),
              hit.latitude(),
              hit.longitude(),
              hit.distanceKm()));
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
    if (!"approved".equals(pharmacy.getVerificationStatus()) || !pharmacy.isAcceptOnlineOrders()) {
      throw ApiException.notFound(ShopRules.PHARMACY);
    }
    Page query = CustomerBodies.check(() -> ShopRules.page(page, size));
    org.springframework.data.domain.Page<InventoryProduct> listed =
        products.shelf(
            pharmacyId,
            PageRequest.of(
                query.page() - 1, query.size(), Sort.by("name").and(Sort.by("productId"))));
    if (listed.isEmpty()) {
      return new Shelf(List.of(), query.page(), query.size(), listed.getTotalElements());
    }
    Map<String, DrugPublic> drugs = new HashMap<>();
    Map<String, FmcgPublic> goods = new HashMap<>();
    index(catalog.many(ids(listed.getContent())), drugs, goods);
    List<Item> items = new ArrayList<>();
    for (InventoryProduct product : listed.getContent()) {
      items.add(item(product, drugs, goods));
    }
    return new Shelf(items, query.page(), query.size(), listed.getTotalElements());
  }

  public record NearbyPharmacy(
      UUID pharmacyId,
      String name,
      String address,
      String city,
      double latitude,
      double longitude,
      BigDecimal distanceKm) {}

  public record NearbyList(List<NearbyPharmacy> pharmacies) {}

  public record Item(
      String productId,
      String name,
      String displayName,
      String pack,
      boolean rxRequired,
      String onlineMrp,
      String onlinePrice) {}

  public record Shelf(List<Item> items, int page, int size, long total) {}

  private static void index(
      PublicProducts found, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    if (found.drug() != null) {
      for (DrugPublic drug : found.drug()) {
        drugs.put(drug.productId(), drug);
      }
    }
    if (found.fmcg() != null) {
      for (FmcgPublic row : found.fmcg()) {
        goods.put(row.productId(), row);
      }
    }
  }

  private static Item item(
      InventoryProduct product, Map<String, DrugPublic> drugs, Map<String, FmcgPublic> goods) {
    DrugPublic drug = drugs.get(product.getProductId());
    FmcgPublic row = goods.get(product.getProductId());
    String catalogName = null;
    String displayName = null;
    String pack = product.getPack();
    boolean rx = product.isPrescriptionRequired();
    if (drug != null) {
      catalogName = drug.productName();
      displayName = drug.displayName();
      pack = drug.pack();
      rx = drug.prescriptionRequired();
    } else if (row != null) {
      catalogName = row.productName();
      displayName = row.displayName();
      pack = row.pack();
      rx = false;
    }
    return new Item(
        product.getProductId(),
        ShopRules.label(catalogName, displayName, product.getName()),
        displayName,
        pack,
        rx,
        ShopRules.money(product.getOnlineMrp()),
        ShopRules.money(product.getOnlinePrice()));
  }

  private static String ids(List<InventoryProduct> products) {
    StringBuilder out = new StringBuilder();
    for (InventoryProduct product : products) {
      if (!out.isEmpty()) {
        out.append(',');
      }
      out.append(product.getProductId());
    }
    return out.toString();
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
