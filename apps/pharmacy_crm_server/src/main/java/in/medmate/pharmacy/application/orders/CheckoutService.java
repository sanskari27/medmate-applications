package in.medmate.pharmacy.application.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartQuote.CouponQuote;
import in.medmate.pharmacy.application.cart.CartQuote.Line;
import in.medmate.pharmacy.application.cart.CartQuote.PayMethod;
import in.medmate.pharmacy.application.cart.CartService;
import in.medmate.pharmacy.application.cart.ports.PrescriptionStatus;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.application.orders.OrderViews.CheckoutBody;
import in.medmate.pharmacy.application.orders.ports.Payments;
import in.medmate.pharmacy.application.orders.ports.Payments.Charge;
import in.medmate.pharmacy.application.orders.ports.Payments.Session;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.domain.cart.CartRules;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.orders.CustomerOrder;
import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import in.medmate.pharmacy.domain.orders.CustomerOrderPharmacy;
import in.medmate.pharmacy.domain.orders.OrderCheckout;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.domain.orders.OrderRules.Part;
import in.medmate.pharmacy.domain.orders.OrderRules.Slice;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderLineRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderPharmacyRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.orders.OrderCheckoutRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutService {

  private final CustomerOrderRepository orders;
  private final CustomerOrderLineRepository lines;
  private final CustomerOrderPharmacyRepository shops;
  private final OrderCheckoutRepository checkouts;
  private final CartService carts;
  private final ShelfMoves shelf;
  private final CouponService coupons;
  private final CustomerWallet wallet;
  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final DeliveryAddressRepository addresses;
  private final PrescriptionStatus prescriptions;
  private final Payments payments;
  private final OrderBook book;
  private final OrderRewards rewards;
  private final OrderViews views;
  private final AppClock clock;
  private final Random random = new SecureRandom();

  public CheckoutService(
      CustomerOrderRepository orders,
      CustomerOrderLineRepository lines,
      CustomerOrderPharmacyRepository shops,
      OrderCheckoutRepository checkouts,
      CartService carts,
      ShelfMoves shelf,
      CouponService coupons,
      CustomerWallet wallet,
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      DeliveryAddressRepository addresses,
      PrescriptionStatus prescriptions,
      Payments payments,
      OrderBook book,
      OrderRewards rewards,
      OrderViews views,
      AppClock clock) {
    this.orders = orders;
    this.lines = lines;
    this.shops = shops;
    this.checkouts = checkouts;
    this.carts = carts;
    this.shelf = shelf;
    this.coupons = coupons;
    this.wallet = wallet;
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.addresses = addresses;
    this.prescriptions = prescriptions;
    this.payments = payments;
    this.book = book;
    this.rewards = rewards;
    this.views = views;
    this.clock = clock;
  }

  @Transactional
  public CheckoutBody checkout(String idempotencyKey, JsonNode body) {
    UUID accountId = customer();
    String key = readKey(idempotencyKey);
    boolean applyWallet = walletFlag(body);
    List<CustomerOrder> existing = orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, key);
    if (!existing.isEmpty()) {
      heal(existing);
      return new CheckoutBody(views.showAll(existing, true));
    }
    try {
      checkouts.saveAndFlush(OrderCheckout.open(accountId, key, clock.instant()));
    } catch (DataIntegrityViolationException exception) {
      List<CustomerOrder> raced = orders.findByAccountIdAndCheckoutKeyOrderByIdAsc(accountId, key);
      if (raced.isEmpty()) {
        throw ApiException.conflict(OrderRules.BLOCKED);
      }
      heal(raced);
      return new CheckoutBody(views.showAll(raced, true));
    }
    Cart cart = carts.get();
    if (!cart.checkoutAllowed()) {
      throw ApiException.conflict(CartRules.refusal(cart.checkoutBlockers(), OrderRules.BLOCKED));
    }
    // The cart can move to another pharmacy between the customer's last look and this request.
    if (body != null
        && body.hasNonNull("expectedPayable")
        && !cart.totals().payable().equals(body.get("expectedPayable").asText())) {
      throw ApiException.conflict(OrderRules.CHANGED);
    }
    if (!enabled(cart)) {
      throw new ApiException(
          HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_METHOD_DISABLED", OrderRules.METHOD);
    }
    Account account = accounts.findById(accountId).orElseThrow();
    String phone = readPhone(account.getPhone());
    String name = OrderRules.customerName(account.getDisplayName());
    DeliveryAddress address =
        addresses
            .findByAccountIdAndSelectedTrue(accountId)
            .orElseThrow(() -> ApiException.conflict(OrderRules.BLOCKED));
    Map<UUID, List<Line>> grouped = group(cart.lines());
    for (Map.Entry<UUID, List<Line>> entry : grouped.entrySet()) {
      for (Line line : entry.getValue()) {
        stock(entry.getKey(), line);
      }
    }
    BigDecimal payable = decimal(cart.totals().payable());
    boolean online = OrderRules.online(cart.paymentMethod());
    checkPayable(cart.paymentMethod(), payable);
    int spent = 0;
    if (applyWallet) {
      int room = OrderRules.walletRoom(payable, online);
      if (room > 0) {
        spent = wallet.debit(accountId, room);
      }
    }
    if (spent > 0) {
      payable = payable.subtract(BigDecimal.valueOf(spent).setScale(2));
      checkPayable(cart.paymentMethod(), payable);
    }
    BigDecimal discount = decimal(cart.totals().discount());
    BigDecimal platform = decimal(cart.totals().platformFee());
    BigDecimal extra =
        decimal(cart.totals().taxTotal())
            .add(decimal(cart.totals().handlingFee()))
            .add(decimal(cart.totals().codFee()))
            .add(decimal(cart.totals().instantFee()))
            .add(decimal(cart.totals().delivery()));
    List<Part> parts = new ArrayList<>();
    for (Map.Entry<UUID, List<Line>> entry : grouped.entrySet()) {
      BigDecimal merchandise = BigDecimal.ZERO.setScale(2);
      for (Line line : entry.getValue()) {
        merchandise = merchandise.add(decimal(line.lineTotal()));
      }
      parts.add(new Part(entry.getKey(), merchandise));
    }
    List<Slice> slices = OrderRules.split(parts, discount, platform, extra, spent);
    List<BigDecimal> taxes = OrderRules.weighted(parts, decimal(cart.totals().taxTotal()));
    List<BigDecimal> handlings = OrderRules.weighted(parts, decimal(cart.totals().handlingFee()));
    List<BigDecimal> codFees = OrderRules.weighted(parts, decimal(cart.totals().codFee()));
    List<BigDecimal> instants = OrderRules.weighted(parts, decimal(cart.totals().instantFee()));
    String instructions = instructions(body, address.getRiderNote());
    CouponQuote coupon = cart.coupon();
    if (coupon != null && coupon.problem() == null) {
      coupons.redeem(accountId, coupon.code(), slices.get(0).pharmacyId(), key);
    }
    Instant now = clock.instant();
    List<CustomerOrder> created = new ArrayList<>();
    if (online) {
      created.add(
          card(
              accountId,
              key,
              cart,
              address,
              name,
              phone,
              slices,
              grouped,
              payable,
              now,
              decimal(cart.totals().taxTotal()),
              decimal(cart.totals().handlingFee()),
              decimal(cart.totals().codFee()),
              decimal(cart.totals().instantFee()),
              instructions));
    } else {
      for (int index = 0; index < slices.size(); index++) {
        created.add(
            cod(
                accountId,
                key,
                cart,
                address,
                name,
                phone,
                slices.get(index),
                grouped,
                now,
                taxes.get(index),
                handlings.get(index),
                codFees.get(index),
                instants.get(index),
                instructions));
      }
    }
    carts.clear(accountId);
    List<UUID> ids = new ArrayList<>();
    for (CustomerOrder order : created) {
      ids.add(order.getId());
    }
    rewards.schedule(ids);
    return new CheckoutBody(views.showAll(created, true));
  }

  private CustomerOrder card(
      UUID accountId,
      String key,
      Cart cart,
      DeliveryAddress address,
      String name,
      String phone,
      List<Slice> slices,
      Map<UUID, List<Line>> grouped,
      BigDecimal payable,
      Instant now,
      BigDecimal tax,
      BigDecimal handling,
      BigDecimal codFee,
      BigDecimal instant,
      String instructions) {
    BigDecimal merchandise = BigDecimal.ZERO.setScale(2);
    BigDecimal discount = BigDecimal.ZERO.setScale(2);
    BigDecimal platform = BigDecimal.ZERO.setScale(2);
    BigDecimal extra = BigDecimal.ZERO.setScale(2);
    int walletSpent = 0;
    for (Slice slice : slices) {
      merchandise = merchandise.add(slice.merchandise());
      discount = discount.add(slice.discount());
      platform = platform.add(slice.platform());
      extra = extra.add(slice.extra());
      walletSpent += slice.wallet();
    }
    CustomerOrder order =
        CustomerOrder.open(
            UUID.randomUUID(),
            accountId,
            key,
            address.getId(),
            cart.paymentMethod(),
            cart.deliveryType(),
            coupon(cart),
            cart.prescriptionUploadId(),
            OrderRules.PAYMENT_PENDING,
            OrderRules.PENDING,
            merchandise,
            BigDecimal.ZERO.setScale(2),
            discount,
            platform,
            extra,
            payable,
            walletSpent,
            name,
            phone,
            address.getLatitude(),
            address.getLongitude(),
            OrderRules.otp(random),
            now);
    order.setFeeParts(tax, handling, codFee, instant);
    order.setDeliveryInstructions(instructions);
    Session session =
        payments.open(new Charge(order.getId().toString(), payable, phone, cart.paymentMethod()));
    order.setCashfreeOrderId(session.orderId());
    order.setPaymentSessionId(session.sessionId());
    orders.save(order);
    for (Slice slice : slices) {
      saveShop(order.getId(), slice);
      saveLines(order.getId(), grouped.get(slice.pharmacyId()));
    }
    book.move(order, OrderRules.PAYMENT_PENDING, null);
    return order;
  }

  private CustomerOrder cod(
      UUID accountId,
      String key,
      Cart cart,
      DeliveryAddress address,
      String name,
      String phone,
      Slice slice,
      Map<UUID, List<Line>> grouped,
      Instant now,
      BigDecimal tax,
      BigDecimal handling,
      BigDecimal codFee,
      BigDecimal instant,
      String instructions) {
    CustomerOrder order =
        CustomerOrder.open(
            UUID.randomUUID(),
            accountId,
            key,
            address.getId(),
            "COD",
            cart.deliveryType(),
            coupon(cart),
            cart.prescriptionUploadId(),
            OrderRules.opening(
                prescription(grouped.get(slice.pharmacyId())), covered(accountId, cart)),
            OrderRules.codPayment(slice.payable()),
            slice.merchandise(),
            BigDecimal.ZERO.setScale(2),
            slice.discount(),
            slice.platform(),
            slice.extra(),
            slice.payable(),
            slice.wallet(),
            name,
            phone,
            address.getLatitude(),
            address.getLongitude(),
            OrderRules.otp(random),
            now);
    order.setFeeParts(tax, handling, codFee, instant);
    order.setDeliveryInstructions(instructions);
    orders.save(order);
    saveShop(order.getId(), slice);
    saveLines(order.getId(), grouped.get(slice.pharmacyId()));
    book.move(order, order.getStatus(), null);
    return order;
  }

  private void saveShop(UUID orderId, Slice slice) {
    Pharmacy pharmacy = pharmacies.findById(slice.pharmacyId()).orElse(null);
    String shopName =
        pharmacy == null || pharmacy.getName() == null ? "Pharmacy" : pharmacy.getName();
    shops.save(
        CustomerOrderPharmacy.open(
            orderId,
            slice.pharmacyId(),
            shopName,
            pharmacy == null ? null : pharmacy.getLatitude(),
            pharmacy == null ? null : pharmacy.getLongitude(),
            slice.merchandise(),
            slice.discount(),
            slice.platform(),
            slice.extra(),
            slice.wallet(),
            slice.payable()));
  }

  private void saveLines(UUID orderId, List<Line> rows) {
    for (Line line : rows) {
      lines.save(
          CustomerOrderLine.open(
              orderId,
              line.assignedPharmacyId(),
              line.productId(),
              OrderRules.lineName(line.name(), line.productId()),
              line.image(),
              line.qty(),
              decimal(line.onlinePrice()),
              decimal(line.lineTotal()),
              line.requiresPrescription()));
    }
  }

  private void stock(UUID pharmacyId, Line line) {
    List<Integer> quantities = new ArrayList<>();
    for (ShelfBatch batch : shelf.list(pharmacyId)) {
      if (line.productId().equals(batch.productId())) {
        quantities.add(batch.qty());
      }
    }
    int onHand = OrderRules.onHand(quantities);
    OrderHttp.check(() -> OrderRules.requireStock(onHand, line.qty()));
  }

  private boolean covered(UUID accountId, Cart cart) {
    return OrderRules.covered(prescriptions.of(accountId, cart.prescriptionUploadId()));
  }

  private static boolean prescription(List<Line> rows) {
    for (Line line : rows) {
      if (line.requiresPrescription()) {
        return true;
      }
    }
    return false;
  }

  private static String coupon(Cart cart) {
    if (cart.coupon() == null) {
      return null;
    }
    return cart.coupon().code();
  }

  private void heal(List<CustomerOrder> rows) {
    List<UUID> pending = new ArrayList<>();
    for (CustomerOrder row : rows) {
      if (!row.isRewardGranted()) {
        pending.add(row.getId());
      }
    }
    if (!pending.isEmpty()) {
      rewards.schedule(pending);
    }
  }

  private static Map<UUID, List<Line>> group(List<Line> rows) {
    Map<UUID, List<Line>> grouped = new LinkedHashMap<>();
    for (Line line : rows) {
      if (line.assignedPharmacyId() == null) {
        throw ApiException.badRequest(OrderRules.EMPTY);
      }
      grouped.computeIfAbsent(line.assignedPharmacyId(), id -> new ArrayList<>()).add(line);
    }
    if (grouped.isEmpty()) {
      throw ApiException.badRequest(OrderRules.EMPTY);
    }
    return grouped;
  }

  private static boolean enabled(Cart cart) {
    if (cart.paymentMethod() == null) {
      return false;
    }
    for (PayMethod method : cart.paymentMethods()) {
      if (cart.paymentMethod().equals(method.type()) && method.enabled()) {
        return true;
      }
    }
    return false;
  }

  static String instructions(JsonNode body, String note) {
    String chosen = note;
    if (body != null && body.isObject() && body.hasNonNull("deliveryInstructions")) {
      JsonNode node = body.get("deliveryInstructions");
      if (!node.isTextual()) {
        throw ApiException.badRequest("Delivery instructions are not valid");
      }
      chosen = node.asText();
    }
    if (chosen == null) {
      return null;
    }
    String trimmed = chosen.trim().replaceAll("\\s+", " ");
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > 240) {
      throw ApiException.badRequest("Delivery instructions are too long");
    }
    return trimmed;
  }

  static boolean walletFlag(JsonNode body) {
    if (body == null || body.isNull()) {
      return false;
    }
    if (!body.isObject()) {
      throw ApiException.badRequest("applyWallet must be true or false");
    }
    if (!body.has("applyWallet") || body.get("applyWallet").isNull()) {
      return false;
    }
    if (!body.get("applyWallet").isBoolean()) {
      throw ApiException.badRequest("applyWallet must be true or false");
    }
    return body.get("applyWallet").booleanValue();
  }

  private static void checkPayable(String method, BigDecimal payable) {
    OrderHttp.check(() -> OrderRules.onlinePayable(method, payable));
  }

  private static String readKey(String key) {
    final String value = key;
    String[] out = new String[1];
    OrderHttp.check(() -> out[0] = OrderRules.idempotency(value));
    return out[0];
  }

  private static String readPhone(String phone) {
    String[] out = new String[1];
    OrderHttp.check(() -> out[0] = OrderRules.nationalPhone(phone));
    return out[0];
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }

  private static BigDecimal decimal(String value) {
    return new BigDecimal(value);
  }
}
