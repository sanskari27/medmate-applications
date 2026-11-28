package in.medmate.pharmacy_server.coupons.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.medmate.pharmacy_server.coupons.CouponAccess;
import in.medmate.pharmacy_server.coupons.CouponRules;
import in.medmate.pharmacy_server.coupons.store.CouponStore;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.config.MedmateIdentityProperties;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class CouponService {

    private final CouponStore coupons;
    private final DocumentStore documents;
    private final MedmateIdentityProperties properties;
    private final Clock clock;

    public CouponService(
            CouponStore coupons, DocumentStore documents, MedmateIdentityProperties properties, Clock clock) {
        this.coupons = coupons;
        this.documents = documents;
        this.properties = properties;
        this.clock = clock;
    }

    public CouponViews.ListResponse list(AccountPrincipal actor, PageQuery page) {
        requireManage(actor);
        List<CouponViews.Summary> rows = coupons.page(page.size(), page.offset()).stream()
                .map(this::summary)
                .toList();
        return new CouponViews.ListResponse(rows, page.page(), page.size(), coupons.count());
    }

    public CouponViews.One read(AccountPrincipal actor, UUID id) {
        requireManage(actor);
        return one(platform(id));
    }

    @Transactional
    public CouponViews.One create(AccountPrincipal actor, JsonNode body, CouponRules.Upload banner) {
        requireManage(actor);
        CouponRules.Prepared prepared = CouponRules.prepareCreate(body);
        if (prepared.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, prepared.problem());
        }
        String bannerProblem = CouponRules.bannerProblem(banner, true);
        if (bannerProblem != null) {
            throw problem(HttpStatus.BAD_REQUEST, bannerProblem);
        }
        if (!coupons.pharmaciesExist(prepared.draft().pharmacyIds())) {
            throw problem(HttpStatus.BAD_REQUEST, "Pharmacy was not found");
        }
        UUID id = UUID.randomUUID();
        String contentType = CouponRules.media(banner.contentType());
        String key = bannerKey(id);
        documents.put(key, contentType, banner.body());
        try {
            return one(coupons.insert(id, prepared.draft(), key, contentType, clock.instant(), null));
        } catch (DuplicateKeyException exception) {
            documents.delete(key);
            throw problem(HttpStatus.BAD_REQUEST, "Coupon code is already in use");
        }
    }

    @Transactional
    public CouponViews.One update(AccountPrincipal actor, UUID id, JsonNode body, CouponRules.Upload banner) {
        requireManage(actor);
        CouponStore.CouponRow current = platform(id);
        CouponRules.Prepared prepared = CouponRules.prepareUpdate(body, draft(current));
        if (prepared.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, prepared.problem());
        }
        String bannerProblem = CouponRules.bannerProblem(banner, false);
        if (bannerProblem != null) {
            throw problem(HttpStatus.BAD_REQUEST, bannerProblem);
        }
        if (!coupons.pharmaciesExist(prepared.draft().pharmacyIds())) {
            throw problem(HttpStatus.BAD_REQUEST, "Pharmacy was not found");
        }
        String key = current.bannerKey();
        String contentType = current.bannerContentType();
        if (banner != null && banner.body() != null && banner.body().length > 0) {
            contentType = CouponRules.media(banner.contentType());
            key = bannerKey(id);
            documents.delete(current.bannerKey());
            documents.put(key, contentType, banner.body());
        }
        return coupons.update(id, prepared.draft(), key, contentType, clock.instant())
                .map(this::one)
                .orElseThrow(CouponService::missing);
    }

    public CouponViews.PharmacyList listForPharmacy(AccountPrincipal actor) {
        requirePharmacy(actor, CouponAccess.READ, "Coupons cannot be read");
        List<CouponViews.PharmacyCoupon> rows = coupons.ownedBy(actor.pharmacyId()).stream()
                .map(this::pharmacyView)
                .toList();
        return new CouponViews.PharmacyList(rows);
    }

    @Transactional
    public CouponViews.PharmacyOne createForPharmacy(AccountPrincipal actor, JsonNode body, CouponRules.Upload banner) {
        requirePharmacy(actor, CouponAccess.CREATE, "Coupons cannot be created");
        CouponRules.Prepared prepared = CouponRules.prepareCreate(forPharmacy(body, actor.pharmacyId()));
        if (prepared.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, prepared.problem());
        }
        String bannerProblem = CouponRules.bannerProblem(banner, true);
        if (bannerProblem != null) {
            throw problem(HttpStatus.BAD_REQUEST, bannerProblem);
        }
        if (!coupons.pharmaciesExist(List.of(actor.pharmacyId()))) {
            throw problem(HttpStatus.BAD_REQUEST, "Pharmacy was not found");
        }
        return new CouponViews.PharmacyOne(pharmacyView(storeNew(prepared.draft(), banner, actor.pharmacyId())));
    }

    @Transactional
    public CouponViews.PharmacyOne updateForPharmacy(
            AccountPrincipal actor, UUID id, JsonNode body, CouponRules.Upload banner) {
        requirePharmacy(actor, CouponAccess.UPDATE, "Coupons cannot be updated");
        CouponStore.CouponRow current =
                coupons.findOwned(actor.pharmacyId(), id).orElseThrow(CouponService::missing);
        CouponRules.Prepared prepared =
                CouponRules.prepareUpdate(forPharmacy(body, actor.pharmacyId()), draft(current));
        if (prepared.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, prepared.problem());
        }
        String bannerProblem = CouponRules.bannerProblem(banner, false);
        if (bannerProblem != null) {
            throw problem(HttpStatus.BAD_REQUEST, bannerProblem);
        }
        String key = current.bannerKey();
        String contentType = current.bannerContentType();
        if (banner != null && banner.body() != null && banner.body().length > 0) {
            contentType = CouponRules.media(banner.contentType());
            key = bannerKey(id);
            documents.delete(current.bannerKey());
            documents.put(key, contentType, banner.body());
        }
        return coupons.update(id, prepared.draft(), key, contentType, clock.instant())
                .map(this::pharmacyView)
                .map(CouponViews.PharmacyOne::new)
                .orElseThrow(CouponService::missing);
    }

    public Optional<CouponRules.Quote> quoteFor(UUID customerId, String code, BigDecimal orderTotal, UUID pharmacyId) {
        Optional<CouponStore.CouponRow> found = coupons.findByCode(code);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CouponStore.CouponRow row = found.get();
        return Optional.of(CouponRules.quote(
                snapshot(row),
                row.redemptionCount(),
                coupons.redemptionsForCustomer(row.id(), customerId),
                orderTotal,
                pharmacyId,
                clock.instant()));
    }

    public CouponViews.StoreOffers forPharmacy(AccountPrincipal actor, String pharmacyId) {
        if (!CouponAccess.customer(actor)) {
            throw problem(HttpStatus.FORBIDDEN, "This action is not allowed.");
        }
        UUID id = pharmacyId(pharmacyId);
        if (!coupons.pharmaciesExist(List.of(id))) {
            throw problem(HttpStatus.NOT_FOUND, "Pharmacy was not found");
        }
        List<CouponViews.StoreOffer> offers = new ArrayList<>();
        for (CouponStore.CouponRow row : coupons.accepting(id, clock.instant())) {
            offers.add(new CouponViews.StoreOffer(
                    row.id(), row.code(), row.title(), row.discountType(), money(row.discountValue())));
        }
        return new CouponViews.StoreOffers(offers);
    }

    public CouponViews.Preview preview(AccountPrincipal actor, JsonNode body) {
        if (!CouponAccess.customer(actor)) {
            throw problem(HttpStatus.FORBIDDEN, "This action is not allowed.");
        }
        CouponRules.PreviewRequest request = CouponRules.previewRequest(body);
        if (request.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, request.problem());
        }
        CouponStore.CouponRow row = coupons.findByCode(request.code())
                .orElseThrow(() -> problem(HttpStatus.BAD_REQUEST, "Coupon is not recognised"));
        CouponRules.Quote quote = CouponRules.quote(
                snapshot(row),
                row.redemptionCount(),
                coupons.redemptionsForCustomer(row.id(), actor.id()),
                request.orderTotal(),
                request.pharmacyId(),
                clock.instant());
        if (quote.problem() != null) {
            throw problem(HttpStatus.BAD_REQUEST, quote.problem());
        }
        return new CouponViews.Preview(
                row.code(),
                row.title(),
                row.discountType(),
                money(row.discountValue()),
                money(quote.orderTotal()),
                money(quote.discount()),
                money(quote.payable()),
                banner(row));
    }

    private CouponViews.One one(CouponStore.CouponRow row) {
        List<UUID> pharmacyIds = "selected".equals(row.pharmacyScope()) ? coupons.pharmacyIds(row.id()) : List.of();
        return new CouponViews.One(detail(row, pharmacyIds));
    }

    private CouponViews.Summary summary(CouponStore.CouponRow row) {
        return new CouponViews.Summary(
                row.id(),
                row.code(),
                row.title(),
                row.discountType(),
                money(row.discountValue()),
                money(row.maxDiscount()),
                money(row.minOrder()),
                row.startsAt(),
                row.endsAt(),
                row.maxRedemptions(),
                row.maxPerCustomer(),
                row.pharmacyScope(),
                row.pharmacyCount(),
                row.active(),
                row.redemptionCount(),
                banner(row));
    }

    private CouponViews.Detail detail(CouponStore.CouponRow row, List<UUID> pharmacyIds) {
        return new CouponViews.Detail(
                row.id(),
                row.code(),
                row.title(),
                row.discountType(),
                money(row.discountValue()),
                money(row.maxDiscount()),
                money(row.minOrder()),
                row.startsAt(),
                row.endsAt(),
                row.maxRedemptions(),
                row.maxPerCustomer(),
                row.pharmacyScope(),
                pharmacyIds,
                row.active(),
                row.redemptionCount(),
                banner(row),
                row.createdAt(),
                row.updatedAt());
    }

    private CouponStore.CouponRow storeNew(CouponRules.Draft draft, CouponRules.Upload banner, UUID ownerPharmacyId) {
        UUID id = UUID.randomUUID();
        String contentType = CouponRules.media(banner.contentType());
        String key = bannerKey(id);
        documents.put(key, contentType, banner.body());
        try {
            return coupons.insert(id, draft, key, contentType, clock.instant(), ownerPharmacyId);
        } catch (DuplicateKeyException exception) {
            documents.delete(key);
            throw problem(HttpStatus.BAD_REQUEST, "Coupon code is already in use");
        }
    }

    private CouponStore.CouponRow platform(UUID id) {
        CouponStore.CouponRow row = coupons.find(id).orElseThrow(CouponService::missing);
        if (row.ownerPharmacyId() != null) {
            throw missing();
        }
        return row;
    }

    private CouponViews.PharmacyCoupon pharmacyView(CouponStore.CouponRow row) {
        return new CouponViews.PharmacyCoupon(
                row.id(),
                row.code(),
                row.title(),
                row.discountType(),
                money(row.discountValue()),
                money(row.maxDiscount()),
                money(row.minOrder()),
                row.startsAt(),
                row.endsAt(),
                row.maxRedemptions(),
                row.maxPerCustomer(),
                row.active(),
                row.redemptionCount(),
                banner(row));
    }

    private static JsonNode forPharmacy(JsonNode body, UUID pharmacyId) {
        if (body == null || !body.isObject()) {
            return body;
        }
        ObjectNode copy = ((ObjectNode) body).deepCopy();
        copy.put("pharmacyScope", "selected");
        ArrayNode ids = copy.putArray("pharmacyIds");
        ids.add(pharmacyId.toString());
        return copy;
    }

    private static void requirePharmacy(AccountPrincipal actor, String key, String detail) {
        if (!CouponAccess.pharmacy(actor, key)) {
            throw problem(HttpStatus.FORBIDDEN, detail);
        }
    }

    private CouponViews.Banner banner(CouponStore.CouponRow row) {
        return new CouponViews.Banner(row.bannerContentType(), documents.url(row.bannerKey()));
    }

    private CouponRules.Draft draft(CouponStore.CouponRow row) {
        List<UUID> pharmacyIds = "selected".equals(row.pharmacyScope()) ? coupons.pharmacyIds(row.id()) : List.of();
        return new CouponRules.Draft(
                row.code(),
                row.title(),
                row.discountType(),
                row.discountValue(),
                row.maxDiscount(),
                row.minOrder(),
                row.startsAt(),
                row.endsAt(),
                row.maxRedemptions(),
                row.maxPerCustomer(),
                row.pharmacyScope(),
                pharmacyIds,
                row.active());
    }

    private CouponRules.Snapshot snapshot(CouponStore.CouponRow row) {
        List<UUID> pharmacyIds = "selected".equals(row.pharmacyScope()) ? coupons.pharmacyIds(row.id()) : List.of();
        return new CouponRules.Snapshot(
                row.code(),
                row.title(),
                row.discountType(),
                row.discountValue(),
                row.maxDiscount(),
                row.minOrder(),
                row.startsAt(),
                row.endsAt(),
                row.maxRedemptions(),
                row.maxPerCustomer(),
                row.pharmacyScope(),
                pharmacyIds,
                row.active());
    }

    private String bannerKey(UUID id) {
        return properties.uploadPrefix() + "/coupon-banners/" + id;
    }

    private static void requireManage(AccountPrincipal actor) {
        if (!CouponAccess.manage(actor)) {
            throw problem(HttpStatus.FORBIDDEN, "This action is not allowed.");
        }
    }

    private static UUID pharmacyId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw problem(HttpStatus.NOT_FOUND, "Pharmacy was not found");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException exception) {
            throw problem(HttpStatus.NOT_FOUND, "Pharmacy was not found");
        }
    }

    private static ApiProblem missing() {
        return problem(HttpStatus.NOT_FOUND, "Coupon was not found");
    }

    private static ApiProblem problem(HttpStatus status, String detail) {
        String title =
                switch (status) {
                    case BAD_REQUEST -> "Bad request";
                    case FORBIDDEN -> "Forbidden";
                    case NOT_FOUND -> "Not found";
                    default -> status.getReasonPhrase();
                };
        return new ApiProblem(status, title, detail);
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
