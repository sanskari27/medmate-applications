package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.annotation.JsonInclude;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderEvent;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.riders.RiderLocation;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderEventRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OrderViews {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final CustomerOrderEventRepository events;
  private final DeliveryAddressRepository addresses;
  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final WalletAccountRepository wallets;
  private final PrescriptionUploadRepository uploads;

  public OrderViews(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      CustomerOrderEventRepository events,
      DeliveryAddressRepository addresses,
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      WalletAccountRepository wallets,
      PrescriptionUploadRepository uploads) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.events = events;
    this.addresses = addresses;
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.wallets = wallets;
    this.uploads = uploads;
  }

  public List<OrderView> showAll(List<CustomerOrder> rows, boolean otp) {
    List<OrderView> views = new ArrayList<>();
    for (CustomerOrder order : rows) {
      views.add(show(order, otp));
    }
    return views;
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
    List<LineView> rendered = new ArrayList<>();
    for (CustomerOrderLine line : lines.findByOrderIdOrderByIdAsc(order.getId())) {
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
    for (CustomerOrderPharmacy shop : shops.findByOrderIdOrderByPharmacyIdAsc(order.getId())) {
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
    for (CustomerOrderEvent event : events.findByOrderIdOrderByOccurredAtAscIdAsc(order.getId())) {
      history.add(new EventView(event.getStatus(), event.getOccurredAt()));
    }
    AddressView address = null;
    if (order.getAddressId() != null) {
      DeliveryAddress row = value(addresses.findById(order.getAddressId()));
      if (row != null) {
        address =
            new AddressView(
                row.getLabel(),
                row.getLine1(),
                row.getLine2(),
                row.getLandmark(),
                row.getCity(),
                row.getPincode(),
                row.getLatitude(),
                row.getLongitude(),
                row.getReceiverName(),
                row.getReceiverPhone());
      }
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
    WalletAccount wallet = value(wallets.findById(order.getAccountId()));
    int earned = order.getRiderEarnRupees() == null ? 0 : order.getRiderEarnRupees();
    String fileName = null;
    String contentType = null;
    if (order.getPrescriptionUploadId() != null) {
      PrescriptionUpload upload = value(uploads.findById(order.getPrescriptionUploadId()));
      if (upload != null) {
        fileName = upload.getFileName();
        contentType = upload.getContentType();
      }
    }
    List<UUID> siblings = new ArrayList<>();
    for (CustomerOrder other :
        orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(
            order.getAccountId(), order.getCheckoutKey())) {
      if (!other.getId().equals(order.getId())) {
        siblings.add(other.getId());
      }
    }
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
        new RewardView(earned, wallet == null ? 0 : wallet.getBalance()),
        OrderRules.text(order.getTaxTotal()),
        OrderRules.text(order.getHandlingFee()),
        OrderRules.text(order.getCodFee()),
        OrderRules.text(order.getInstantFee()),
        fileName,
        contentType,
        order.getHandedTo(),
        order.getHandedToName(),
        rider,
        siblings);
  }

  // shortcut: a socket can replace polling when the rider app cannot poll
  public TrackView track(CustomerOrder order, RiderLocation fix, boolean otp) {
    LocationView rider = null;
    if (fix != null) {
      rider = new LocationView(fix.getLatitude(), fix.getLongitude(), fix.getRecordedAt());
    }
    return new TrackView(show(order, otp), rider);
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
      double latitude,
      double longitude,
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
