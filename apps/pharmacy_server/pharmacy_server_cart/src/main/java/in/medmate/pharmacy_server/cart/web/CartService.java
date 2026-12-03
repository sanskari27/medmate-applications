package in.medmate.pharmacy_server.cart.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.CartRules;
import in.medmate.pharmacy_server.cart.StackRules;
import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.catalog.CatalogDocuments;
import in.medmate.pharmacy_server.catalog.CatalogStore;
import in.medmate.pharmacy_server.coupons.CouponRules;
import in.medmate.pharmacy_server.coupons.web.CouponService;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.DeliveryChargePolicy;
import in.medmate.pharmacy_server.customer.NearbyRules;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.store.NearbyStore;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.stock.store.StockStore;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class CartService {

    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final String CURRENCY = "INR";
    private static final Pattern COUPON = Pattern.compile("[A-Z0-9-]{4,20}");
    private static final String SELECT_ADDRESS = "Select a delivery address";
    private static final String RX_NOT_UPLOADED = "NOT_UPLOADED";
    private static final String RX_PENDING_VERIFICATION = "PENDING_VERIFICATION";
    private static final String RX_VERIFIED = "VERIFIED";
    private static final String RX_REJECTED = "REJECTED";

    private final CartStore carts;
    private final AddressStore addresses;
    private final NearbyStore nearby;
    private final StockStore stock;
    private final CatalogStore catalog;
    private final CouponService coupons;
    private final CartPrescriptionReader prescriptions;
    private final CartOptions options;
    private final CashfreePayments cashfree;
    private final Clock clock;

    public CartService(
            CartStore carts,
            AddressStore addresses,
            NearbyStore nearby,
            StockStore stock,
            CatalogStore catalog,
            CouponService coupons,
            CartPrescriptionReader prescriptions,
            CartOptions options,
            CashfreePayments cashfree,
            Clock clock) {
        this.carts = carts;
        this.addresses = addresses;
        this.nearby = nearby;
        this.stock = stock;
        this.catalog = catalog;
        this.coupons = coupons;
        this.prescriptions = prescriptions;
        this.options = options;
        this.cashfree = cashfree;
        this.clock = clock;
    }

    public CartViews.Cart get(AccountPrincipal actor) {
        requireCustomer(actor);
        return view(actor);
    }

    /**
     * Builds the priced cart for checkout: same data as the view, but fails with a clear problem
     * when any checkout blocker is still open.
     */
    public CartViews.Cart checkoutView(AccountPrincipal actor) {
        CartViews.Cart cart = view(actor);
        if (!cart.checkoutAllowed()) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Checkout blocked", String.join(", ", cart.checkoutBlockers()));
        }
        return cart;
    }

    @Transactional
    public CartViews.Cart saveLine(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        CartRules.LineChange change = CartRules.line(body);
        if (change.problem() != null) {
            throw bad(change.problem());
        }
        if (!known(change.productId())) {
            throw bad("Product was not found");
        }
        carts.ensure(actor.id(), clock.instant());
        if (!carts.hasLine(actor.id(), change.productId()) && carts.lineCount(actor.id()) >= CartRules.MAX_LINES) {
            throw bad("Cart is full");
        }
        carts.saveLine(actor.id(), change.productId(), change.qty(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart deleteLine(AccountPrincipal actor, String productId) {
        requireCustomer(actor);
        carts.ensure(actor.id(), clock.instant());
        carts.deleteLine(actor.id(), productId == null ? "" : productId.trim(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart savePharmacies(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        CartRules.PharmacyChoice choice = CartRules.pharmacies(body);
        if (choice.problem() != null) {
            throw bad(choice.problem());
        }
        carts.ensure(actor.id(), clock.instant());
        carts.replacePharmacies(actor.id(), choice.pharmacyIds(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart saveCoupon(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        String code = couponCode(body);
        if (coupons.quoteFor(actor.id(), code, BigDecimal.ONE, null).isEmpty()) {
            throw bad("Coupon is not recognised");
        }
        carts.ensure(actor.id(), clock.instant());
        carts.coupon(actor.id(), code, clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart clearCoupon(AccountPrincipal actor) {
        requireCustomer(actor);
        carts.ensure(actor.id(), clock.instant());
        carts.clearCoupon(actor.id(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart savePaymentMethod(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        CartRules.PaymentChoice choice = CartRules.paymentMethod(body);
        if (choice.problem() != null) {
            throw bad(choice.problem());
        }
        if (!paymentOpen(choice.type())) {
            throw new ApiProblem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment method disabled", "PAYMENT_METHOD_DISABLED");
        }
        carts.ensure(actor.id(), clock.instant());
        carts.paymentMethod(actor.id(), choice.type(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart saveDeliveryType(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        CartRules.DeliveryChoice choice = CartRules.deliveryType(body);
        if (choice.problem() != null) {
            throw bad(choice.problem());
        }
        carts.ensure(actor.id(), clock.instant());
        carts.deliveryType(actor.id(), choice.type(), clock.instant());
        return view(actor);
    }

    @Transactional
    public CartViews.Cart attachPrescription(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        UUID uploadId = CartRules.prescriptionUploadId(body);
        Optional<CartPrescriptionReader.Upload> upload =
                uploadId == null ? Optional.empty() : prescriptions.find(actor.id(), uploadId);
        if (uploadId == null || upload.isEmpty()) {
            throw new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Prescription was not found");
        }
        carts.ensure(actor.id(), clock.instant());
        carts.attachPrescription(actor.id(), uploadId, clock.instant());
        return view(actor);
    }

    private CartViews.Cart view(AccountPrincipal actor) {
        CartStore.CartRow cart = carts.find(actor.id()).orElse(null);
        List<CartStore.LineRow> stored = cart == null ? List.of() : carts.lines(actor.id());
        List<UUID> chosen = cart == null ? List.of() : carts.pharmacies(actor.id());
        String couponCode = cart == null ? null : cart.couponCode();
        UUID prescriptionUploadId = cart == null ? null : cart.prescriptionUploadId();
        String paymentMethod = cart == null ? null : cart.paymentMethod();
        String deliveryType = cart == null ? null : cart.deliveryType();
        AddressStore.AddressRow address = addresses.selected(actor.id()).orElse(null);
        List<CartRules.Line> lines = new ArrayList<>();
        for (CartStore.LineRow row : stored) {
            lines.add(new CartRules.Line(row.productId(), row.qty()));
        }
        Map<String, String> names = names(lines);
        Map<String, String> images = images(lines);
        Map<String, Boolean> rx = rxFlags(lines);
        List<CartRules.Offer> offers = address == null ? List.of() : offers(address, lines);
        Market market = new Market(offers);
        StackRules.Selection selection = StackRules.select(lines, offers);
        StackRules.Stack selected = selectedStack(selection.stacks(), chosen);
        Map<String, UUID> assignment = selected == null ? Map.of() : selected.assignment();
        List<CartViews.Line> lineViews = new ArrayList<>();
        for (CartRules.Line line : lines) {
            lineViews.add(lineView(
                    line,
                    assignment.get(line.productId()),
                    names.getOrDefault(line.productId(), line.productId()),
                    images.get(line.productId()),
                    rx.getOrDefault(line.productId(), false),
                    market));
        }
        Priced priced = price(actor.id(), couponCode, selection.stacks(), selected, market, lines);
        CartViews.Prescription prescription = prescription(lines, rx, prescriptionUploadId, actor);
        List<String> blockers = blockers(lines, address, selected, prescription, paymentMethod, deliveryType);
        return new CartViews.Cart(
                lineViews,
                priced.stacks(),
                selection.unfulfillableItems(),
                priced.pharmacies(),
                couponCode == null ? null : new CartViews.CouponAttachment(couponCode, priced.couponProblem()),
                prescription,
                totals(priced, paymentMethod, deliveryType),
                paymentMethods(),
                deliveryTypes(),
                selected != null && sameSet(chosen, selected.pharmacyIds()) ? CartRules.CHOSEN : CartRules.RECOMMENDED,
                address == null ? SELECT_ADDRESS : null,
                blockers.isEmpty(),
                blockers,
                paymentMethod,
                deliveryType,
                prescriptionUploadId);
    }

    private static StackRules.Stack selectedStack(List<StackRules.Stack> stacks, List<UUID> chosen) {
        if (chosen == null || chosen.isEmpty()) {
            return stacks.isEmpty() ? null : stacks.get(0);
        }
        for (StackRules.Stack stack : stacks) {
            if (sameSet(chosen, stack.pharmacyIds())) {
                return stack;
            }
        }
        return stacks.isEmpty() ? null : stacks.get(0);
    }

    private static boolean sameSet(List<UUID> left, List<UUID> right) {
        return Set.copyOf(left).equals(Set.copyOf(right));
    }

    private Priced price(
            UUID customerId,
            String couponCode,
            List<StackRules.Stack> stacks,
            StackRules.Stack selected,
            Market market,
            List<CartRules.Line> lines) {
        boolean couponMissing = couponCode != null
                && coupons.quoteFor(customerId, couponCode, BigDecimal.ONE, null)
                        .isEmpty();
        String couponProblem = couponMissing ? "Coupon is not recognised" : null;
        BigDecimal merchandise = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal delivery = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal discount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal payable = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        List<CartViews.Stack> stackViews = new ArrayList<>();
        int rank = 0;
        for (StackRules.Stack stack : stacks) {
            rank++;
            boolean isSelected = stack == selected;
            List<CartViews.StackPharmacy> pharmacies = new ArrayList<>();
            BigDecimal stackTotal = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
            for (UUID pharmacy : stack.pharmacyIds()) {
                List<String> assigned = assignedTo(pharmacy, stack.assignment());
                BigDecimal groupMerchandise = market.merchandise(pharmacy, assigned, lines);
                Double distance = market.distance(pharmacy);
                DeliveryChargePolicy.Quote charge = DeliveryChargePolicy.quote(distance == null ? 0.0 : distance);
                BigDecimal groupDelivery =
                        assigned.isEmpty() ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY) : charge.amount();
                BigDecimal groupDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
                String problem = null;
                if (isSelected && !assigned.isEmpty() && couponCode != null) {
                    if (couponMissing) {
                        problem = "Coupon is not recognised";
                    } else {
                        Optional<CouponRules.Quote> quote =
                                coupons.quoteFor(customerId, couponCode, groupMerchandise, pharmacy);
                        if (quote.isEmpty()) {
                            problem = "Coupon is not recognised";
                        } else if (quote.get().problem() != null) {
                            problem = quote.get().problem();
                        } else {
                            groupDiscount = quote.get().discount();
                        }
                    }
                }
                BigDecimal groupPayable = CartRules.payable(groupMerchandise, groupDiscount, groupDelivery);
                if (isSelected && !assigned.isEmpty()) {
                    merchandise = merchandise.add(groupMerchandise);
                    delivery = delivery.add(groupDelivery);
                    discount = discount.add(groupDiscount);
                    payable = payable.add(groupPayable);
                }
                if (!assigned.isEmpty()) {
                    stackTotal = stackTotal.add(groupPayable);
                }
                pharmacies.add(new CartViews.StackPharmacy(
                        pharmacy,
                        market.name(pharmacy),
                        distance,
                        assigned,
                        money(groupMerchandise),
                        distance == null
                                ? null
                                : new CartViews.DeliveryCharge(
                                        money(DeliveryChargePolicy.quote(distance)
                                                .amount()),
                                        distance),
                        money(groupDiscount),
                        problem,
                        money(groupPayable)));
            }
            stackViews.add(
                    new CartViews.Stack(rank, stack.pharmacyIds().size(), pharmacies, money(stackTotal), isSelected));
        }
        List<CartViews.Pharmacy> pharmacies = pharmacyViews(market, lines, selected);
        return new Priced(stackViews, pharmacies, couponProblem, merchandise, delivery, discount, payable);
    }

    private List<CartViews.Pharmacy> pharmacyViews(
            Market market, List<CartRules.Line> lines, StackRules.Stack selected) {
        List<CartViews.Pharmacy> views = new ArrayList<>();
        for (UUID pharmacy : market.pharmacies()) {
            List<String> supply = market.supply(pharmacy, lines);
            boolean eligible = !supply.isEmpty();
            List<String> assigned = selected == null ? List.of() : assignedTo(pharmacy, selected.assignment());
            boolean inStack = selected != null && selected.pharmacyIds().contains(pharmacy);
            Double distance = eligible ? market.distance(pharmacy) : null;
            DeliveryChargePolicy.Quote charge = distance == null
                    ? new DeliveryChargePolicy.Quote(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY), 0)
                    : DeliveryChargePolicy.quote(distance);
            BigDecimal groupMerchandise = inStack ? market.merchandise(pharmacy, assigned, lines) : BigDecimal.ZERO;
            views.add(new CartViews.Pharmacy(
                    pharmacy,
                    eligible ? market.name(pharmacy) : null,
                    distance,
                    inStack,
                    inStack,
                    eligible,
                    supply,
                    assigned,
                    money(groupMerchandise),
                    distance == null ? null : new CartViews.DeliveryCharge(money(charge.amount()), charge.distanceKm()),
                    money(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY)),
                    null,
                    money(BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY))));
        }
        views.sort(Comparator.<CartViews.Pharmacy>comparingDouble(
                        pharmacy -> pharmacy.distanceKm() == null ? Double.MAX_VALUE : pharmacy.distanceKm())
                .thenComparing(CartViews.Pharmacy::pharmacyId));
        return views;
    }

    private static List<String> assignedTo(UUID pharmacy, Map<String, UUID> assignment) {
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, UUID> entry : assignment.entrySet()) {
            if (pharmacy.equals(entry.getValue())) {
                ids.add(entry.getKey());
            }
        }
        return ids;
    }

    private static List<String> blockers(
            List<CartRules.Line> lines,
            AddressStore.AddressRow address,
            StackRules.Stack selected,
            CartViews.Prescription prescription,
            String paymentMethod,
            String deliveryType) {
        List<String> blockers = new ArrayList<>();
        if (lines.isEmpty()) {
            blockers.add("EMPTY_CART");
        }
        if (address == null) {
            blockers.add("SELECT_ADDRESS");
        }
        if (selected == null && !lines.isEmpty()) {
            blockers.add("NO_STACK");
        }
        if (paymentMethod == null && !lines.isEmpty()) {
            blockers.add("SELECT_PAYMENT_METHOD");
        }
        if (deliveryType == null && !lines.isEmpty()) {
            blockers.add("SELECT_DELIVERY_TYPE");
        }
        if (prescription.required() && !rxReady(prescription)) {
            blockers.add("PRESCRIPTION_REQUIRED");
        }
        return blockers;
    }

    private CartViews.Prescription prescription(
            List<CartRules.Line> lines,
            Map<String, Boolean> rxFlags,
            UUID prescriptionUploadId,
            AccountPrincipal actor) {
        String uploadStatus = prescriptionUploadId == null
                ? null
                : prescriptions
                        .find(actor.id(), prescriptionUploadId)
                        .map(CartPrescriptionReader.Upload::status)
                        .orElse(null);
        List<CartViews.PrescriptionItem> items = new ArrayList<>();
        boolean required = false;
        for (CartRules.Line line : lines) {
            if (!rxFlags.getOrDefault(line.productId(), false)) {
                continue;
            }
            required = true;
            items.add(new CartViews.PrescriptionItem(line.productId(), rxStatus(uploadStatus)));
        }
        return new CartViews.Prescription(required, items);
    }

    /**
     * Checkout needs an attached upload that is still under review or already approved.
     * Platform or pharmacy staff can finish verification after the order is placed.
     */
    private static boolean rxReady(CartViews.Prescription prescription) {
        return prescription.items().stream()
                .allMatch(item -> RX_PENDING_VERIFICATION.equals(item.status()) || RX_VERIFIED.equals(item.status()));
    }

    private static String rxStatus(String uploadStatus) {
        if (uploadStatus == null) {
            return RX_NOT_UPLOADED;
        }
        return switch (uploadStatus) {
            case "pending" -> RX_PENDING_VERIFICATION;
            case "approved" -> RX_VERIFIED;
            case "rejected" -> RX_REJECTED;
            default -> RX_NOT_UPLOADED;
        };
    }

    private List<CartViews.PaymentMethod> paymentMethods() {
        List<CartViews.PaymentMethod> methods = new ArrayList<>();
        for (String type : List.of(CartRules.COD, CartRules.CARD, CartRules.UPI)) {
            boolean enabled = paymentOpen(type);
            methods.add(new CartViews.PaymentMethod(type, enabled, paymentReason(type, enabled)));
        }
        return methods;
    }

    private boolean paymentOpen(String type) {
        if (CartRules.COD.equals(type) || !cashfree.configured()) {
            return options.paymentEnabled(type);
        }
        return cashfree.enabled(type);
    }

    private String paymentReason(String type, boolean enabled) {
        if (enabled || CartRules.COD.equals(type)) {
            return null;
        }
        return cashfree.configured() ? cashfree.unavailableReason(type) : "COMING_SOON";
    }

    private List<CartViews.DeliveryType> deliveryTypes() {
        return List.of(
                new CartViews.DeliveryType(CartRules.STANDARD, true, money(BigDecimal.ZERO.setScale(2)), null),
                new CartViews.DeliveryType(CartRules.INSTANT, true, money(options.instantFee()), null));
    }

    private CartViews.Totals totals(Priced priced, String paymentMethod, String deliveryType) {
        BigDecimal codFee = CartRules.COD.equals(paymentMethod)
                ? options.codFee()
                : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal instantFee = CartRules.INSTANT.equals(deliveryType)
                ? options.instantFee()
                : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal fees = options.taxTotal()
                .add(options.platformFee())
                .add(options.handlingFee())
                .add(codFee)
                .add(instantFee);
        return new CartViews.Totals(
                CURRENCY,
                money(priced.merchandise()),
                money(priced.delivery()),
                money(priced.discount()),
                money(options.taxTotal()),
                money(options.platformFee()),
                money(options.handlingFee()),
                money(codFee),
                money(instantFee),
                money(priced.payable().add(fees)));
    }

    private List<CartRules.Offer> offers(AddressStore.AddressRow address, List<CartRules.Line> lines) {
        if (lines.isEmpty()) {
            return List.of();
        }
        List<NearbyStore.NearbyRow> pharmacies =
                nearby.within(address.latitude(), address.longitude(), NearbyRules.MAX_DISTANCE_KM);
        if (pharmacies.isEmpty()) {
            return List.of();
        }
        Map<UUID, NearbyStore.NearbyRow> byId = new LinkedHashMap<>();
        for (NearbyStore.NearbyRow pharmacy : pharmacies) {
            byId.put(pharmacy.pharmacyId(), pharmacy);
        }
        List<String> productIds = new ArrayList<>();
        for (CartRules.Line line : lines) {
            productIds.add(line.productId());
        }
        String month = YearMonth.now(clock.withZone(ZONE)).toString();
        List<CartRules.Offer> offers = new ArrayList<>();
        for (StockStore.OnlineListing listing : stock.onlineListings(byId.keySet(), productIds, month)) {
            NearbyStore.NearbyRow pharmacy = byId.get(listing.pharmacyId());
            if (pharmacy == null) {
                continue;
            }
            offers.add(new CartRules.Offer(
                    pharmacy.pharmacyId(),
                    pharmacy.name(),
                    pharmacy.distanceKm(),
                    listing.productId(),
                    listing.onlineMrp(),
                    listing.onlinePrice(),
                    listing.availableQty()));
        }
        return offers;
    }

    private CartViews.Line lineView(
            CartRules.Line line,
            UUID assigned,
            String name,
            String image,
            boolean requiresPrescription,
            Market market) {
        List<CartRules.Offer> alternatives = new ArrayList<>();
        for (CartRules.Offer offer : market.offersFor(line.productId())) {
            if (offer.availableQty() >= line.qty()) {
                alternatives.add(offer);
            }
        }
        alternatives.sort(
                Comparator.comparingDouble(CartRules.Offer::distanceKm).thenComparing(CartRules.Offer::pharmacyId));
        List<CartViews.Alternative> alternativeViews = new ArrayList<>();
        for (CartRules.Offer offer : alternatives) {
            DeliveryChargePolicy.Quote charge = DeliveryChargePolicy.quote(offer.distanceKm());
            alternativeViews.add(new CartViews.Alternative(
                    offer.pharmacyId(),
                    offer.pharmacyName(),
                    offer.distanceKm(),
                    money(offer.onlineMrp()),
                    money(offer.onlinePrice()),
                    offer.availableQty(),
                    new CartViews.DeliveryCharge(money(charge.amount()), charge.distanceKm())));
        }
        CartRules.Offer chosen = assigned == null ? null : market.offer(assigned, line.productId());
        if (chosen == null || chosen.availableQty() < line.qty()) {
            return new CartViews.Line(
                    line.productId(),
                    name,
                    image,
                    line.qty(),
                    null,
                    null,
                    null,
                    null,
                    false,
                    requiresPrescription,
                    alternativeViews);
        }
        BigDecimal total =
                chosen.onlinePrice().multiply(BigDecimal.valueOf(line.qty())).setScale(2, RoundingMode.HALF_UP);
        return new CartViews.Line(
                line.productId(),
                name,
                image,
                line.qty(),
                chosen.pharmacyId(),
                money(chosen.onlineMrp()),
                money(chosen.onlinePrice()),
                money(total),
                true,
                requiresPrescription,
                alternativeViews);
    }

    private Map<String, String> names(List<CartRules.Line> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        List<String> ids = new ArrayList<>();
        for (CartRules.Line line : lines) {
            ids.add(line.productId());
        }
        CatalogStore.Found found = catalog.findMany(ids);
        Map<String, String> names = new LinkedHashMap<>();
        for (CatalogDocuments.DrugDetail drug : found.drug()) {
            names.put(drug.productId(), label(drug.displayName(), drug.productName()));
        }
        for (CatalogDocuments.FmcgDetail fmcg : found.fmcg()) {
            names.put(fmcg.productId(), label(fmcg.displayName(), fmcg.productName()));
        }
        return names;
    }

    private Map<String, String> images(List<CartRules.Line> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        List<String> ids = new ArrayList<>();
        for (CartRules.Line line : lines) {
            ids.add(line.productId());
        }
        CatalogStore.Found found = catalog.findMany(ids);
        Map<String, String> images = new LinkedHashMap<>();
        for (CatalogDocuments.DrugDetail drug : found.drug()) {
            String image = firstImage(drug.images());
            if (image != null) {
                images.put(drug.productId(), image);
            }
        }
        for (CatalogDocuments.FmcgDetail fmcg : found.fmcg()) {
            String image = firstImage(fmcg.images());
            if (image != null) {
                images.put(fmcg.productId(), image);
            }
        }
        return images;
    }

    private static String firstImage(List<String> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        String url = images.get(0);
        if (url == null) {
            return null;
        }
        String trimmed = url.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Map<String, Boolean> rxFlags(List<CartRules.Line> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        List<String> ids = new ArrayList<>();
        for (CartRules.Line line : lines) {
            ids.add(line.productId());
        }
        CatalogStore.Found found = catalog.findMany(ids);
        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (CatalogDocuments.DrugDetail drug : found.drug()) {
            flags.put(drug.productId(), drug.prescriptionRequired());
        }
        for (CatalogDocuments.FmcgDetail fmcg : found.fmcg()) {
            flags.put(fmcg.productId(), false);
        }
        return flags;
    }

    private boolean known(String productId) {
        CatalogStore.Found found = catalog.findMany(List.of(productId));
        return found.missing().isEmpty();
    }

    private static String couponCode(JsonNode body) {
        if (body == null
                || !body.isObject()
                || body.get("code") == null
                || !body.get("code").isTextual()) {
            throw bad("Coupon code is required");
        }
        String code = body.get("code").asText().trim().toUpperCase();
        if (!COUPON.matcher(code).matches()) {
            throw bad("Coupon code is not valid");
        }
        return code;
    }

    private static String label(String displayName, String productName) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName;
        }
        return productName;
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static void requireCustomer(AccountPrincipal actor) {
        if (!CustomerAccess.allowed(actor)) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
        }
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    /** Offers indexed by pharmacy and product. */
    private static final class Market {

        private final Map<UUID, Map<String, CartRules.Offer>> shelves;
        private final Map<UUID, CartRules.Offer> anyOffer;
        private final Map<String, List<CartRules.Offer>> byProduct;

        Market(List<CartRules.Offer> offers) {
            this.shelves = new LinkedHashMap<>();
            this.anyOffer = new LinkedHashMap<>();
            this.byProduct = new LinkedHashMap<>();
            for (CartRules.Offer offer : offers) {
                shelves.computeIfAbsent(offer.pharmacyId(), key -> new LinkedHashMap<>())
                        .put(offer.productId(), offer);
                anyOffer.putIfAbsent(offer.pharmacyId(), offer);
                byProduct
                        .computeIfAbsent(offer.productId(), key -> new ArrayList<>())
                        .add(offer);
            }
        }

        List<UUID> pharmacies() {
            return new ArrayList<>(anyOffer.keySet());
        }

        CartRules.Offer offer(UUID pharmacyId, String productId) {
            return shelves.getOrDefault(pharmacyId, Map.of()).get(productId);
        }

        List<CartRules.Offer> offersFor(String productId) {
            return byProduct.getOrDefault(productId, List.of());
        }

        String name(UUID pharmacyId) {
            CartRules.Offer offer = anyOffer.get(pharmacyId);
            return offer == null ? null : offer.pharmacyName();
        }

        Double distance(UUID pharmacyId) {
            CartRules.Offer offer = anyOffer.get(pharmacyId);
            return offer == null ? null : offer.distanceKm();
        }

        List<String> supply(UUID pharmacyId, List<CartRules.Line> lines) {
            List<String> ids = new ArrayList<>();
            for (CartRules.Line line : lines) {
                CartRules.Offer offer = offer(pharmacyId, line.productId());
                if (offer != null && offer.availableQty() >= line.qty()) {
                    ids.add(line.productId());
                }
            }
            return ids;
        }

        BigDecimal merchandise(UUID pharmacyId, List<String> productIds, List<CartRules.Line> lines) {
            Map<String, Integer> quantities = new LinkedHashMap<>();
            for (CartRules.Line line : lines) {
                quantities.put(line.productId(), line.qty());
            }
            BigDecimal total = BigDecimal.ZERO;
            for (String productId : productIds) {
                CartRules.Offer shelf = offer(pharmacyId, productId);
                Integer qty = quantities.get(productId);
                if (shelf == null || qty == null) {
                    continue;
                }
                total = total.add(shelf.onlinePrice().multiply(BigDecimal.valueOf(qty)));
            }
            return total.setScale(2, RoundingMode.HALF_UP);
        }
    }

    private record Priced(
            List<CartViews.Stack> stacks,
            List<CartViews.Pharmacy> pharmacies,
            String couponProblem,
            BigDecimal merchandise,
            BigDecimal delivery,
            BigDecimal discount,
            BigDecimal payable) {}
}
