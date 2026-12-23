package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.ShipTo;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class OrderViews {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final CustomerOrderEventRepository events;
  private final PrescriptionUploadPageRepository pages;
  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final WalletAccountRepository wallets;
  private final PrescriptionUploadRepository uploads;

  public OrderViews(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      CustomerOrderEventRepository events,
      PrescriptionUploadPageRepository pages,
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      WalletAccountRepository wallets,
      PrescriptionUploadRepository uploads) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.events = events;
    this.pages = pages;
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.wallets = wallets;
    this.uploads = uploads;
  }

  public List<OrderView> showAll(List<CustomerOrder> rows, boolean otp) {
    Parts parts = parts(rows);
    List<OrderView> views = new ArrayList<>();
    for (CustomerOrder order : rows) {
      views.add(show(order, otp, true, parts));
    }
    return views;
  }

  /** What belongs to each order, read once for the whole list. */
  private record Parts(
      Map<UUID, List<CustomerOrderLine>> lines,
      Map<UUID, List<CustomerOrderPharmacy>> shops,
      Map<UUID, List<CustomerOrderEvent>> events,
      Map<UUID, List<PrescriptionUploadPage>> pages,
      Map<UUID, WalletAccount> wallets,
      List<CustomerOrder> siblings) {}

  private Parts parts(List<CustomerOrder> rows) {
    if (rows.isEmpty()) {
      return new Parts(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of());
    }
    Set<UUID> ids = new LinkedHashSet<>();
    Set<UUID> customers = new LinkedHashSet<>();
    Set<UUID> people = new LinkedHashSet<>();
    Set<UUID> files = new LinkedHashSet<>();
    Set<String> keys = new LinkedHashSet<>();
    for (CustomerOrder order : rows) {
      ids.add(order.getId());
      customers.add(order.getAccountId());
      keys.add(order.getCheckoutKey());
      if (order.getRiderAccountId() != null) {
        people.add(order.getRiderAccountId());
      }
      if (order.getPrescriptionUploadId() != null) {
        files.add(order.getPrescriptionUploadId());
      }
    }
    Map<UUID, List<CustomerOrderPharmacy>> sellers =
        shops.findByOrderIdInOrderByPharmacyIdAsc(ids).stream()
            .collect(Collectors.groupingBy(CustomerOrderPharmacy::getOrderId));
    if (rows.size() > 1) {
      // Fills the session, so the single reads in show() do not go to the database again.
      Set<UUID> stores = new LinkedHashSet<>();
      sellers.values().forEach(some -> some.forEach(shop -> stores.add(shop.getPharmacyId())));
      for (Pharmacy store : pharmacies.findAllById(stores)) {
        people.add(store.getOwnerAccountId());
      }
      people.addAll(customers);
      accounts.findAllById(people);
      uploads.findAllById(files);
    }
    return new Parts(
        lines.findByOrderIdInOrderByIdAsc(ids).stream()
            .collect(Collectors.groupingBy(CustomerOrderLine::getOrderId)),
        sellers,
        events.findByOrderIdInOrderByOccurredAtAscIdAsc(ids).stream()
            .collect(Collectors.groupingBy(CustomerOrderEvent::getOrderId)),
        files.isEmpty()
            ? Map.of()
            : pages.findByUploadIdIn(files).stream()
                .collect(Collectors.groupingBy(PrescriptionUploadPage::getUploadId)),
        wallets.findAllById(customers).stream()
            .collect(Collectors.toMap(WalletAccount::getCustomerId, wallet -> wallet)),
        orders.findByAccountIdInAndCheckoutKeyInOrderByIdAsc(customers, keys));
  }

  public OrderList counted(List<CustomerOrder> rows) {
    return OrderList.counted(showAll(rows, true));
  }

  public OrderList desk(List<CustomerOrder> rows, boolean otp) {
    return OrderList.blank(showAll(rows, otp));
  }

  public OrderView show(CustomerOrder order, boolean otp) {
    return show(order, otp, true);
  }

  public OrderView show(CustomerOrder order, boolean otp, boolean session) {
    return show(order, otp, session, parts(List.of(order)));
  }

  private OrderView show(CustomerOrder order, boolean otp, boolean session, Parts parts) {
    List<LineView> rendered = new ArrayList<>();
    for (CustomerOrderLine line : parts.lines().getOrDefault(order.getId(), List.of())) {
      rendered.add(
          new LineView(
              line.getId(),
              line.getOrderId(),
              line.getPharmacyId(),
              line.getProductId(),
              line.getName(),
              line.getImage(),
              line.getQty(),
              OrderRules.text(line.getUnitPrice()),
              OrderRules.text(line.getLineTotal()),
              line.isRequiresPrescription()));
    }
    List<PharmacyView> pharmacies = new ArrayList<>();
    EtaView eta = null;
    for (CustomerOrderPharmacy shop : parts.shops().getOrDefault(order.getId(), List.of())) {
      PharmacyView view = pharmacy(order, shop);
      pharmacies.add(view);
      if (eta == null && view.distanceKm() != null) {
        OrderRules.Minutes minutes = OrderRules.eta(view.distanceKm());
        if (minutes != null) {
          eta = new EtaView(view.distanceKm(), minutes.low(), minutes.high());
        }
      }
    }
    List<EventView> history = new ArrayList<>();
    for (CustomerOrderEvent event : parts.events().getOrDefault(order.getId(), List.of())) {
      history.add(new EventView(event.getStatus(), event.getOccurredAt()));
    }
    AddressView address = null;
    ShipTo place = order.getShipTo();
    if (place != null) {
      address =
          new AddressView(
              place.label(),
              place.line1(),
              place.line2(),
              place.landmark(),
              place.city(),
              place.pincode(),
              order.getCustomerLatitude(),
              order.getCustomerLongitude(),
              place.receiverName(),
              place.receiverPhone());
    }
    PaymentView payment = null;
    if (order.getCashfreeOrderId() != null) {
      String sessionId =
          session && OrderRules.PAYMENT_PENDING.equals(order.getStatus())
              ? order.getPaymentSessionId()
              : null;
      payment =
          new PaymentView(
              "cashfree", order.getPaymentStatus(), order.getCashfreeOrderId(), sessionId);
    }
    Account account = value(accounts.findById(order.getAccountId()));
    CustomerView customer =
        account == null
            ? null
            : new CustomerView(account.getId(), account.getPhone(), account.getDisplayName());
    PersonView rider = null;
    if (order.getRiderAccountId() != null) {
      Account person = value(accounts.findById(order.getRiderAccountId()));
      rider =
          new PersonView(
              order.getRiderAccountId(),
              person == null ? null : person.getPhone(),
              person == null ? null : person.getDisplayName());
    }
    WalletAccount wallet = parts.wallets().get(order.getAccountId());
    String fileName = null;
    String contentType = null;
    int prescriptionPages = 0;
    if (order.getPrescriptionUploadId() != null) {
      PrescriptionUpload upload = value(uploads.findById(order.getPrescriptionUploadId()));
      if (upload != null) {
        fileName = upload.getFileName();
        contentType = upload.getContentType();
        prescriptionPages =
            Math.max(1, parts.pages().getOrDefault(upload.getId(), List.of()).size());
      }
    }
    // Every order of a split checkout, this one included. One order alone has no list.
    List<UUID> siblings =
        parts.siblings().stream()
            .filter(other -> other.getAccountId().equals(order.getAccountId()))
            .filter(other -> other.getCheckoutKey().equals(order.getCheckoutKey()))
            .map(CustomerOrder::getId)
            .toList();
    siblings = siblings.size() > 1 ? siblings : List.of();
    return new OrderView(
        order.getId(),
        order.getStatus(),
        order.getStatusNote(),
        order.getPaymentMethod(),
        order.getPaymentStatus(),
        order.getDeliveryType(),
        order.getCouponCode(),
        order.getPrescriptionUploadId(),
        order.getRiderAccountId(),
        OrderRules.text(order.getMerchandise()),
        OrderRules.text(order.getDeliveryFee()),
        OrderRules.text(order.getDiscount()),
        OrderRules.text(order.getPlatformFee()),
        OrderRules.text(order.getExtraFee()),
        OrderRules.text(order.getPayable()),
        order.getWalletSpent(),
        "INR",
        otp ? order.getDeliveryOtp() : null,
        order.isDeliveryOtpMatched(),
        payment,
        rendered,
        pharmacies,
        address,
        history,
        order.getCreatedAt(),
        order.getUpdatedAt(),
        customer,
        order.getDeliveryInstructions(),
        eta,
        new RewardView(0, wallet == null ? 0 : wallet.getBalance()),
        OrderRules.text(order.getTaxTotal()),
        OrderRules.text(order.getHandlingFee()),
        OrderRules.text(order.getCodFee()),
        OrderRules.text(order.getInstantFee()),
        fileName,
        contentType,
        prescriptionPages,
        order.getHandedTo(),
        order.getHandedToName(),
        rider,
        siblings);
  }

  /**
   * What a rider may see. Names of medicines and the customer's wallet are never needed for a
   * delivery. Contact details are shown only to the rider who carries the order.
   */
  public OrderView rider(CustomerOrder order, boolean contact) {
    OrderView view = show(order, false, false);
    List<LineView> parcel = new ArrayList<>();
    for (LineView line : view.lines()) {
      parcel.add(
          new LineView(
              line.id(),
              line.orderId(),
              line.pharmacyId(),
              null,
              null,
              null,
              line.qty(),
              line.unitPrice(),
              line.lineTotal(),
              line.requiresPrescription()));
    }
    AddressView place = view.address();
    if (place != null && !contact) {
      place =
          new AddressView(
              null,
              null,
              null,
              null,
              place.city(),
              place.pincode(),
              place.latitude(),
              place.longitude(),
              null,
              null);
    }
    return new OrderView(
        view.id(),
        view.status(),
        view.statusNote(),
        view.paymentMethod(),
        view.paymentStatus(),
        view.deliveryType(),
        null,
        null,
        view.riderAccountId(),
        view.merchandise(),
        view.deliveryFee(),
        view.discount(),
        view.platformFee(),
        view.extraFee(),
        view.payable(),
        view.walletSpent(),
        view.currency(),
        null,
        view.deliveryOtpMatched(),
        null,
        parcel,
        view.pharmacies(),
        place,
        view.events(),
        view.createdAt(),
        view.updatedAt(),
        contact ? view.customer() : null,
        contact ? view.deliveryInstructions() : null,
        view.eta(),
        new RewardView(order.getRiderEarnRupees() == null ? 0 : order.getRiderEarnRupees(), 0),
        view.taxTotal(),
        view.handlingFee(),
        view.codFee(),
        view.instantFee(),
        null,
        null,
        0,
        contact ? view.handedTo() : null,
        contact ? view.handedToName() : null,
        view.rider(),
        List.of());
  }

  // shortcut: a socket can replace polling when the rider app cannot poll
  public TrackView track(CustomerOrder order, RiderLocation fix, boolean customer) {
    LocationView rider = null;
    if (fix != null) {
      rider = new LocationView(fix.getLatitude(), fix.getLongitude(), fix.getRecordedAt());
    }
    OrderView view =
        customer ? show(order, true) : rider(order, OrderRules.carrying(order.getStatus()));
    return new TrackView(view, rider);
  }

  private PharmacyView pharmacy(CustomerOrder order, CustomerOrderPharmacy shop) {
    Pharmacy row = value(pharmacies.findById(shop.getPharmacyId()));
    String phone = null;
    if (row != null && row.getOwnerAccountId() != null) {
      Account owner = value(accounts.findById(row.getOwnerAccountId()));
      phone = owner == null ? null : owner.getPhone();
    }
    Double distance = null;
    if (shop.getLatitude() != null
        && shop.getLongitude() != null
        && order.getCustomerLatitude() != null
        && order.getCustomerLongitude() != null) {
      distance =
          OrderRules.km(
              shop.getLatitude(),
              shop.getLongitude(),
              order.getCustomerLatitude(),
              order.getCustomerLongitude());
    }
    return new PharmacyView(
        shop.getOrderId(),
        shop.getPharmacyId(),
        shop.getName(),
        shop.getLatitude(),
        shop.getLongitude(),
        OrderRules.text(shop.getMerchandise()),
        OrderRules.text(shop.getDiscount()),
        OrderRules.text(shop.getPlatformFee()),
        OrderRules.text(shop.getExtraFee()),
        shop.getWalletSpent(),
        OrderRules.text(shop.getPayable()),
        phone,
        row == null ? null : row.getAddress(),
        row == null ? null : row.getCity(),
        row == null ? null : row.getDrugLicenceNo(),
        row == null ? null : row.getPharmacistName(),
        distance);
  }

  private static <T> T value(Optional<T> found) {
    if (found == null || found.isEmpty()) {
      return null;
    }
    return found.get();
  }

  public record OrderStats(int orders, int active, String spentOnDelivered) {}

  public record OrderList(List<OrderView> orders, OrderStats stats) {
    public static OrderList blank(List<OrderView> orders) {
      return new OrderList(orders, new OrderStats(0, 0, "0.00"));
    }

    public static OrderList counted(List<OrderView> orders) {
      int active = 0;
      BigDecimal spent = BigDecimal.ZERO.setScale(2);
      for (OrderView order : orders) {
        if (!OrderRules.DELIVERED.equals(order.status())
            && !OrderRules.CANCELLED.equals(order.status())) {
          active++;
        }
        if (OrderRules.DELIVERED.equals(order.status())) {
          spent = spent.add(new BigDecimal(order.payable()));
        }
      }
      return new OrderList(orders, new OrderStats(orders.size(), active, OrderRules.text(spent)));
    }
  }

  public record OrderView(
      UUID id,
      String status,
      String statusNote,
      String paymentMethod,
      String paymentStatus,
      String deliveryType,
      String couponCode,
      UUID prescriptionUploadId,
      UUID riderAccountId,
      String merchandise,
      String deliveryFee,
      String discount,
      String platformFee,
      String extraFee,
      String payable,
      int walletSpent,
      String currency,
      String deliveryOtp,
      boolean deliveryOtpMatched,
      PaymentView payment,
      List<LineView> lines,
      List<PharmacyView> pharmacies,
      AddressView address,
      List<EventView> events,
      Instant createdAt,
      Instant updatedAt,
      CustomerView customer,
      String deliveryInstructions,
      EtaView eta,
      RewardView reward,
      String taxTotal,
      String handlingFee,
      String codFee,
      String instantFee,
      String prescriptionFileName,
      String prescriptionContentType,
      int prescriptionPages,
      String handedTo,
      String handedToName,
      PersonView rider,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<UUID> checkoutOrderIds) {}

  public record LineView(
      UUID id,
      UUID orderId,
      UUID pharmacyId,
      String productId,
      String name,
      String image,
      int qty,
      String unitPrice,
      String lineTotal,
      boolean requiresPrescription) {}

  public record PharmacyView(
      UUID orderId,
      UUID pharmacyId,
      String name,
      Double latitude,
      Double longitude,
      String merchandise,
      String discount,
      String platformFee,
      String extraFee,
      int walletSpent,
      String payable,
      String phone,
      String address,
      String city,
      String drugLicenceNo,
      String pharmacistName,
      Double distanceKm) {}

  public record AddressView(
      String label,
      String line1,
      String line2,
      String landmark,
      String city,
      String pincode,
      Double latitude,
      Double longitude,
      String receiverName,
      String receiverPhone) {}

  public record EventView(String status, Instant occurredAt) {}

  public record PaymentView(String provider, String status, String orderId, String sessionId) {}

  public record CustomerView(UUID accountId, String phone, String displayName) {}

  public record PersonView(UUID accountId, String phone, String displayName) {}

  public record EtaView(double distanceKm, int minutesLow, int minutesHigh) {}

  public record RewardView(int earned, int walletBalance) {}

  public record LocationView(double latitude, double longitude, Instant recordedAt) {}

  public record TrackView(OrderView order, LocationView rider) {}

  public record CheckoutBody(List<OrderView> orders) {}
}
