package in.medmate.pharmacy_server.orders.store;

import in.medmate.pharmacy_server.orders.AdminOrderRules;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile({"local", "prod", "identity-it"})
public class OrderStore {

    private final JdbcClient jdbc;

    public OrderStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record OrderRow(
            UUID id,
            UUID accountId,
            UUID addressId,
            String paymentMethod,
            String deliveryType,
            String couponCode,
            UUID prescriptionUploadId,
            String status,
            String statusNote,
            UUID riderAccountId,
            String currency,
            BigDecimal merchandise,
            BigDecimal delivery,
            BigDecimal discount,
            BigDecimal taxTotal,
            BigDecimal platformFee,
            BigDecimal handlingFee,
            BigDecimal codFee,
            BigDecimal instantFee,
            BigDecimal payable,
            Instant createdAt,
            Instant updatedAt,
            String paymentStatus,
            String cashfreeOrderId,
            String paymentSessionId,
            UUID checkoutId,
            String deliveryOtp,
            String upiQr) {}

    public record PharmacyRow(
            UUID orderId,
            UUID pharmacyId,
            String name,
            Double distanceKm,
            BigDecimal merchandise,
            BigDecimal delivery,
            BigDecimal discount,
            BigDecimal payable) {}

    public record LineRow(
            UUID orderId,
            String productId,
            String name,
            String image,
            int qty,
            UUID pharmacyId,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            boolean requiresPrescription) {}

    public record EventRow(UUID orderId, String status, Instant occurredAt) {}

    public record PrescriptionFile(UUID uploadId, String objectKey, String contentType, String fileName) {}

    public record ParcelPhoto(String objectKey, String contentType, String fileName) {}

    public record Handover(String receiver, String name) {}

    public record CustomerRef(UUID accountId, String phone, String displayName) {}

    public record AdminSummaryRow(
            UUID id,
            String status,
            String statusNote,
            Instant createdAt,
            Instant updatedAt,
            String customerPhone,
            String customerName,
            String city,
            String pincode,
            List<String> pharmacyNames,
            int lineCount,
            boolean requiresPrescription,
            String deliveryType,
            String paymentMethod,
            String paymentStatus,
            String couponCode,
            boolean riderAssigned,
            BigDecimal merchandise,
            BigDecimal discount,
            BigDecimal payable,
            String currency) {}

    public record LinkedBillRow(UUID pharmacyId, String number, BigDecimal payable, Instant soldAt) {}

    public record AdminFilter(
            String pattern,
            String status,
            String paymentStatus,
            String paymentMethod,
            String deliveryType,
            String prescription,
            Instant from,
            Instant to,
            String sort) {
        public static AdminFilter from(AdminOrderRules.Filter filter) {
            return new AdminFilter(
                    filter.pattern(),
                    filter.status(),
                    filter.paymentStatus(),
                    filter.paymentMethod(),
                    filter.deliveryType(),
                    filter.prescription(),
                    filter.from(),
                    filter.to(),
                    filter.sort());
        }
    }

    private static final String ADMIN_MATCH =
            """
            WHERE (CAST(:status AS text) = '' OR o.status = :status)
              AND (CAST(:paymentStatus AS text) = '' OR o.payment_status = :paymentStatus)
              AND (CAST(:paymentMethod AS text) = '' OR o.payment_method = :paymentMethod)
              AND (CAST(:deliveryType AS text) = '' OR o.delivery_type = :deliveryType)
              AND (CAST(:fromAt AS timestamptz) IS NULL OR o.created_at >= CAST(:fromAt AS timestamptz))
              AND (CAST(:toAt AS timestamptz) IS NULL OR o.created_at <= CAST(:toAt AS timestamptz))
              AND (
                CAST(:prescription AS text) = 'any'
                OR (
                  CAST(:prescription AS text) = 'required'
                  AND EXISTS (
                    SELECT 1 FROM customer_order_line rx
                    WHERE rx.order_id = o.id AND rx.requires_prescription)
                )
                OR (
                  CAST(:prescription AS text) = 'none'
                  AND NOT EXISTS (
                    SELECT 1 FROM customer_order_line rx
                    WHERE rx.order_id = o.id AND rx.requires_prescription)
                )
              )
              AND (
                CAST(:pattern AS text) = ''
                OR CAST(o.id AS text) LIKE :pattern ESCAPE '\\'
                OR lower(COALESCE(a.phone, '')) LIKE :pattern ESCAPE '\\'
                OR lower(COALESCE(a.display_name, '')) LIKE :pattern ESCAPE '\\'
                OR lower(COALESCE(addr.receiver_phone, '')) LIKE :pattern ESCAPE '\\'
                OR lower(COALESCE(o.coupon_code, '')) LIKE :pattern ESCAPE '\\'
                OR EXISTS (
                  SELECT 1 FROM customer_order_pharmacy p
                  WHERE p.order_id = o.id
                    AND lower(COALESCE(p.name, '')) LIKE :pattern ESCAPE '\\')
              )
            """;

    private static final String ADMIN_FROM =
            """
            FROM customer_order o
            LEFT JOIN account a ON a.id = o.account_id
            LEFT JOIN customer_delivery_address addr ON addr.id = o.address_id
            """;

    public void insert(OrderRow order) {
        jdbc.sql(
                        """
                        INSERT INTO customer_order (
                          id, account_id, address_id, payment_method, delivery_type, coupon_code,
                          prescription_upload_id, status, status_note, rider_account_id, currency,
                          merchandise, delivery, discount, tax_total, platform_fee, handling_fee,
                          cod_fee, instant_fee, payable, created_at, updated_at,
                          payment_status, cashfree_order_id, payment_session_id, checkout_id, delivery_otp)
                        VALUES (:id, :account, :address, :payment, :deliveryType, :coupon, :prescription,
                          :status, :note, :rider, :currency, :merchandise, :delivery, :discount, :tax,
                          :platform, :handling, :cod, :instant, :payable, :created, :updated,
                          :paymentStatus, :cashfreeOrder, :paymentSession, :checkout, :deliveryOtp)
                        """)
                .param("id", order.id())
                .param("account", order.accountId())
                .param("address", order.addressId())
                .param("payment", order.paymentMethod())
                .param("deliveryType", order.deliveryType())
                .param("coupon", order.couponCode(), Types.VARCHAR)
                .param("prescription", order.prescriptionUploadId())
                .param("status", order.status())
                .param("note", order.statusNote(), Types.VARCHAR)
                .param("rider", order.riderAccountId())
                .param("currency", order.currency())
                .param("merchandise", order.merchandise())
                .param("delivery", order.delivery())
                .param("discount", order.discount())
                .param("tax", order.taxTotal())
                .param("platform", order.platformFee())
                .param("handling", order.handlingFee())
                .param("cod", order.codFee())
                .param("instant", order.instantFee())
                .param("payable", order.payable())
                .param("created", Timestamp.from(order.createdAt()))
                .param("updated", Timestamp.from(order.updatedAt()))
                .param("paymentStatus", order.paymentStatus())
                .param("cashfreeOrder", order.cashfreeOrderId(), Types.VARCHAR)
                .param("paymentSession", order.paymentSessionId(), Types.VARCHAR)
                .param("checkout", order.checkoutId())
                .param("deliveryOtp", order.deliveryOtp())
                .update();
        event(order.id(), order.status(), order.createdAt());
    }

    public void insertPharmacy(PharmacyRow row) {
        jdbc.sql(
                        """
                        INSERT INTO customer_order_pharmacy (
                          id, order_id, pharmacy_id, name, distance_km, merchandise, delivery, discount, payable)
                        VALUES (:id, :order, :pharmacy, :name, :distance, :merchandise, :delivery, :discount, :payable)
                        """)
                .param("id", UUID.randomUUID())
                .param("order", row.orderId())
                .param("pharmacy", row.pharmacyId())
                .param("name", row.name(), Types.VARCHAR)
                .param("distance", row.distanceKm(), Types.DOUBLE)
                .param("merchandise", row.merchandise())
                .param("delivery", row.delivery())
                .param("discount", row.discount())
                .param("payable", row.payable())
                .update();
    }

    public void insertLine(LineRow row) {
        jdbc.sql(
                        """
                        INSERT INTO customer_order_line (
                          id, order_id, product_id, name, image, qty, pharmacy_id, unit_price, line_total,
                          requires_prescription)
                        VALUES (:id, :order, :product, :name, :image, :qty, :pharmacy, :unit, :total, :rx)
                        """)
                .param("id", UUID.randomUUID())
                .param("order", row.orderId())
                .param("product", row.productId())
                .param("name", row.name())
                .param("image", row.image(), Types.VARCHAR)
                .param("qty", row.qty())
                .param("pharmacy", row.pharmacyId())
                .param("unit", row.unitPrice())
                .param("total", row.lineTotal())
                .param("rx", row.requiresPrescription())
                .update();
    }

    public void event(UUID orderId, String status, Instant occurredAt) {
        jdbc.sql(
                        """
                        INSERT INTO customer_order_event (id, order_id, status, occurred_at)
                        VALUES (:id, :order, :status, :occurred)
                        """)
                .param("id", UUID.randomUUID())
                .param("order", orderId)
                .param("status", status)
                .param("occurred", Timestamp.from(occurredAt))
                .update();
    }

    public void attachSession(UUID orderId, String cashfreeOrderId, String paymentSessionId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE customer_order
                        SET cashfree_order_id = :cashfree, payment_session_id = :session,
                            payment_status = 'PENDING', updated_at = :now
                        WHERE id = :id
                        """)
                .param("cashfree", cashfreeOrderId)
                .param("session", paymentSessionId)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public void saveUpiQr(UUID orderId, String qr, Instant now) {
        jdbc.sql(
                        """
                        UPDATE customer_order
                        SET upi_qr = :qr, updated_at = :now
                        WHERE id = :id
                        """)
                .param("qr", qr)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    /**
     * Records a doorstep collection. The order status stays where the rider left it. Returns 1 only
     * the first time the row becomes paid.
     */
    public int markCollectionPaid(UUID orderId, Instant now) {
        return jdbc.sql(
                        """
                        UPDATE customer_order
                        SET payment_status = 'PAID', upi_qr = NULL, updated_at = :now
                        WHERE id = :id
                          AND payment_method = 'COD'
                          AND payment_status <> 'PAID'
                          AND status <> 'PAYMENT_PENDING'
                          AND status <> 'DELIVERED'
                          AND status <> 'CANCELLED'
                        """)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public Optional<OrderRow> findByCashfreeOrderId(String cashfreeOrderId) {
        return jdbc.sql(select("WHERE o.cashfree_order_id = :id"))
                .param("id", cashfreeOrderId)
                .query(OrderStore::order)
                .optional();
    }

    public int markPaid(UUID orderId, String nextStatus, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status = :status, payment_status = 'PAID', updated_at = :now
                        WHERE id = :id AND status = 'PAYMENT_PENDING'
                        """)
                .param("status", nextStatus)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
        if (updated == 1) {
            event(orderId, nextStatus, now);
        }
        return updated;
    }

    /** Rewrites a paid checkout down to one pharmacy's share. Status stays whatever markPaid set. */
    public void applyShare(
            UUID orderId,
            BigDecimal merchandise,
            BigDecimal delivery,
            BigDecimal discount,
            BigDecimal taxTotal,
            BigDecimal platformFee,
            BigDecimal handlingFee,
            BigDecimal codFee,
            BigDecimal instantFee,
            BigDecimal payable,
            UUID prescriptionUploadId,
            Instant now) {
        jdbc.sql(
                        """
                        UPDATE customer_order
                        SET merchandise = :merchandise, delivery = :delivery, discount = :discount,
                            tax_total = :tax, platform_fee = :platform, handling_fee = :handling,
                            cod_fee = :cod, instant_fee = :instant, payable = :payable,
                            prescription_upload_id = :prescription, updated_at = :now
                        WHERE id = :id
                        """)
                .param("merchandise", merchandise)
                .param("delivery", delivery)
                .param("discount", discount)
                .param("tax", taxTotal)
                .param("platform", platformFee)
                .param("handling", handlingFee)
                .param("cod", codFee)
                .param("instant", instantFee)
                .param("payable", payable)
                .param("prescription", prescriptionUploadId)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public void deleteLines(UUID orderId) {
        jdbc.sql("DELETE FROM customer_order_line WHERE order_id = :id")
                .param("id", orderId)
                .update();
    }

    public void deletePharmacies(UUID orderId) {
        jdbc.sql("DELETE FROM customer_order_pharmacy WHERE order_id = :id")
                .param("id", orderId)
                .update();
    }

    /** Cashfree order that captured a split checkout. The id lives on the first slice. */
    public Optional<String> cashfreeOrderIdForCheckout(UUID checkoutId) {
        return jdbc.sql(
                        """
                        SELECT cashfree_order_id FROM customer_order
                        WHERE checkout_id = :checkout AND cashfree_order_id IS NOT NULL
                        LIMIT 1
                        """)
                .param("checkout", checkoutId)
                .query((rs, number) -> rs.getString("cashfree_order_id"))
                .optional();
    }

    public int markRefunded(UUID orderId, Instant now) {
        return jdbc.sql(
                        """
                        UPDATE customer_order
                        SET payment_status = 'REFUNDED', payment_session_id = NULL, updated_at = :now
                        WHERE id = :id AND payment_status IN ('PAID', 'PENDING')
                        """)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public List<UUID> checkoutOrderIds(UUID checkoutId) {
        return jdbc.sql(
                        """
                        SELECT id FROM customer_order
                        WHERE checkout_id = :checkout
                        ORDER BY created_at ASC, id ASC
                        """)
                .param("checkout", checkoutId)
                .query((rs, number) -> rs.getObject("id", UUID.class))
                .list();
    }

    public int markPaymentFailed(UUID orderId, Instant now) {
        return jdbc.sql(
                        """
                        UPDATE customer_order
                        SET payment_status = 'FAILED', updated_at = :now
                        WHERE id = :id AND status = 'PAYMENT_PENDING'
                        """)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public Optional<OrderRow> find(UUID orderId) {
        return jdbc.sql(select("WHERE o.id = :id"))
                .param("id", orderId)
                .query(OrderStore::order)
                .optional();
    }

    public List<OrderRow> listForAccount(UUID accountId) {
        return jdbc.sql(select("WHERE o.account_id = :account ORDER BY o.created_at DESC, o.id DESC LIMIT 100"))
                .param("account", accountId)
                .query(OrderStore::order)
                .list();
    }

    public List<OrderRow> listByStatuses(List<String> statuses) {
        return jdbc.sql(
                        select(
                                """
                        WHERE o.status IN (:statuses)
                          AND EXISTS (
                            SELECT 1 FROM customer_order_line l
                            WHERE l.order_id = o.id AND l.requires_prescription)
                        ORDER BY o.created_at DESC, o.id DESC
                        LIMIT 100
                        """))
                .param("statuses", statuses)
                .query(OrderStore::order)
                .list();
    }

    public List<OrderRow> listForPharmacy(UUID pharmacyId, List<String> statuses) {
        return jdbc.sql(
                        select(
                                """
                        WHERE o.status IN (:statuses)
                          AND EXISTS (
                            SELECT 1 FROM customer_order_pharmacy p
                            WHERE p.order_id = o.id AND p.pharmacy_id = :pharmacy)
                        ORDER BY o.created_at DESC, o.id DESC
                        LIMIT 100
                        """))
                .param("statuses", statuses)
                .param("pharmacy", pharmacyId)
                .query(OrderStore::order)
                .list();
    }

    public record Geo(Double latitude, Double longitude) {}

    /** One pharmacy stop on an order that is being offered to a rider. */
    public record OfferStop(
            String pharmacyName,
            String pharmacyCity,
            double pharmacyLat,
            double pharmacyLng,
            String dropLine2,
            String dropCity,
            Double dropLat,
            Double dropLng,
            int pickupCount,
            boolean requiresPrescription,
            String paymentMethod) {}

    public record Pickup(UUID orderId, Double latitude, Double longitude) {}

    public record PharmacyPlace(String phone, String address, String city, Double latitude, Double longitude) {}

    private static final String CARRYING_STATUSES =
            "'RIDER_ASSIGNED', 'RIDER_ARRIVED_PHARMACY', 'RIDER_ON_THE_WAY', 'RIDER_ARRIVED_CUSTOMER'";

    public record ActiveRider(UUID orderId, UUID riderId) {}

    public Optional<PharmacyPlace> pharmacyPlace(UUID pharmacyId) {
        return jdbc.sql(
                        """
                        SELECT a.phone, p.address, p.city, p.latitude, p.longitude
                        FROM pharmacy p
                        JOIN account a ON a.id = p.owner_account_id
                        WHERE p.id = :id
                        """)
                .param("id", pharmacyId)
                .query((rs, row) -> new PharmacyPlace(
                        rs.getString("phone"),
                        rs.getString("address"),
                        rs.getString("city"),
                        (Double) rs.getObject("latitude"),
                        (Double) rs.getObject("longitude")))
                .optional();
    }

    public Optional<Geo> pharmacyPin(UUID pharmacyId) {
        return jdbc.sql("SELECT latitude, longitude FROM pharmacy WHERE id = :id")
                .param("id", pharmacyId)
                .query(OrderStore::geo)
                .optional();
    }

    public List<Geo> orderPins(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT p.latitude, p.longitude
                        FROM customer_order_pharmacy link
                        JOIN pharmacy p ON p.id = link.pharmacy_id
                        WHERE link.order_id = :id
                        """)
                .param("id", orderId)
                .query(OrderStore::geo)
                .list();
    }

    public List<OfferStop> offerStops(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT p.name AS pharmacy_name, p.city AS pharmacy_city, p.latitude, p.longitude,
                               a.line2 AS drop_line2, a.city AS drop_city, a.latitude AS drop_lat, a.longitude AS drop_lng,
                               (SELECT COUNT(*) FROM customer_order_pharmacy counted
                                 WHERE counted.order_id = o.id) AS pickup_count,
                               EXISTS (
                                 SELECT 1 FROM customer_order_line line
                                 WHERE line.order_id = o.id AND line.requires_prescription
                               ) AS requires_prescription,
                               o.payment_method
                        FROM customer_order o
                        JOIN customer_order_pharmacy link ON link.order_id = o.id
                        JOIN pharmacy p ON p.id = link.pharmacy_id
                        LEFT JOIN customer_delivery_address a ON a.id = o.address_id
                        WHERE o.id = :id
                          AND p.latitude IS NOT NULL
                          AND p.longitude IS NOT NULL
                        """)
                .param("id", orderId)
                .query(OrderStore::offerStop)
                .list();
    }

    public Optional<Integer> riderEarn(UUID orderId) {
        return jdbc.sql("SELECT rider_earn_rupees FROM customer_order WHERE id = :id")
                .param("id", orderId)
                .query(OrderStore::earn)
                .optional()
                .filter(amount -> amount > 0);
    }

    public void setRiderEarn(UUID orderId, int earnRupees) {
        jdbc.sql("UPDATE customer_order SET rider_earn_rupees = :earn WHERE id = :id")
                .param("earn", earnRupees)
                .param("id", orderId)
                .update();
    }

    public Optional<Geo> addressPin(UUID addressId) {
        if (addressId == null) {
            return Optional.empty();
        }
        return jdbc.sql("SELECT latitude, longitude FROM customer_delivery_address WHERE id = :id")
                .param("id", addressId)
                .query(OrderStore::geo)
                .optional();
    }

    public List<Pickup> assignablePickups() {
        return jdbc.sql(
                        """
                        SELECT o.id AS order_id, p.latitude, p.longitude
                        FROM customer_order o
                        JOIN customer_order_pharmacy link ON link.order_id = o.id
                        JOIN pharmacy p ON p.id = link.pharmacy_id
                        WHERE o.status = 'ASSIGNING_RIDER' AND o.rider_account_id IS NULL
                        """)
                .query((rs, row) ->
                        new Pickup(rs.getObject("order_id", UUID.class), (Double) rs.getObject("latitude"), (Double)
                                rs.getObject("longitude")))
                .list();
    }

    public List<ActiveRider> activeRiders() {
        return jdbc.sql(
                        """
                        SELECT id, rider_account_id FROM customer_order
                        WHERE status IN (%s)
                          AND rider_account_id IS NOT NULL
                        """
                                .formatted(CARRYING_STATUSES))
                .query((rs, row) ->
                        new ActiveRider(rs.getObject("id", UUID.class), rs.getObject("rider_account_id", UUID.class)))
                .list();
    }

    public void setLookingIfNull(UUID orderId, String note, Instant now) {
        jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status_note = :note, updated_at = :now
                        WHERE id = :id AND status_note IS NULL
                        """)
                .param("note", note)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public List<OrderRow> listAssignable() {
        return jdbc.sql(
                        select(
                                """
                        WHERE o.status = 'ASSIGNING_RIDER' AND o.rider_account_id IS NULL
                        ORDER BY o.created_at ASC, o.id ASC
                        LIMIT 100
                        """))
                .query(OrderStore::order)
                .list();
    }

    public List<OrderRow> listForRider(UUID riderAccountId) {
        return jdbc.sql(select(
                        """
                        WHERE o.rider_account_id = :rider
                          AND o.status IN (%s)
                        ORDER BY o.updated_at DESC, o.id DESC
                        LIMIT 100
                        """
                                .formatted(CARRYING_STATUSES)))
                .param("rider", riderAccountId)
                .query(OrderStore::order)
                .list();
    }

    public boolean belongsToPharmacy(UUID orderId, UUID pharmacyId) {
        Integer count = jdbc.sql(
                        """
                        SELECT COUNT(*) FROM customer_order_pharmacy
                        WHERE order_id = :order AND pharmacy_id = :pharmacy
                        """)
                .param("order", orderId)
                .param("pharmacy", pharmacyId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    public Optional<CustomerRef> customer(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT id, phone, display_name
                        FROM account
                        WHERE id = :id
                        """)
                .param("id", accountId)
                .query((rs, number) -> new CustomerRef(
                        rs.getObject("id", UUID.class), rs.getString("phone"), rs.getString("display_name")))
                .optional();
    }

    public List<AdminSummaryRow> listForAdmin(AdminFilter filter, int limit, int offset) {
        return bindAdmin(
                        jdbc.sql(
                                """
                                SELECT o.id, o.status, o.status_note, o.created_at, o.updated_at,
                                       a.phone AS customer_phone, a.display_name AS customer_name,
                                       addr.city, addr.pincode,
                                       (
                                         SELECT COALESCE(array_agg(p.name ORDER BY p.name), ARRAY[]::text[])
                                         FROM customer_order_pharmacy p
                                         WHERE p.order_id = o.id AND p.name IS NOT NULL AND p.name <> ''
                                       ) AS pharmacy_names,
                                       (
                                         SELECT COUNT(*)::int FROM customer_order_line l WHERE l.order_id = o.id
                                       ) AS line_count,
                                       EXISTS (
                                         SELECT 1 FROM customer_order_line rx
                                         WHERE rx.order_id = o.id AND rx.requires_prescription
                                       ) AS requires_prescription,
                                       o.delivery_type, o.payment_method, o.payment_status, o.coupon_code,
                                       (o.rider_account_id IS NOT NULL) AS rider_assigned,
                                       o.merchandise, o.discount, o.payable, o.currency
                                """
                                        + ADMIN_FROM
                                        + ADMIN_MATCH
                                        + adminOrderBy(filter.sort())
                                        + " LIMIT :limit OFFSET :offset"),
                        filter)
                .param("limit", limit)
                .param("offset", offset)
                .query(OrderStore::adminSummary)
                .list();
    }

    public long countForAdmin(AdminFilter filter) {
        Long total = bindAdmin(jdbc.sql("SELECT COUNT(*) " + ADMIN_FROM + ADMIN_MATCH), filter)
                .query(Long.class)
                .single();
        return total == null ? 0L : total;
    }

    public Map<String, Long> statusCountsForAdmin(AdminFilter filter) {
        AdminFilter withoutStatus = new AdminFilter(
                filter.pattern(),
                "",
                filter.paymentStatus(),
                filter.paymentMethod(),
                filter.deliveryType(),
                filter.prescription(),
                filter.from(),
                filter.to(),
                filter.sort());
        Map<String, Long> counts = new LinkedHashMap<>();
        bindAdmin(
                        jdbc.sql("SELECT o.status, COUNT(*) AS total " + ADMIN_FROM + ADMIN_MATCH
                                + " GROUP BY o.status"),
                        withoutStatus)
                .query((rs, number) -> {
                    counts.put(rs.getString("status"), rs.getLong("total"));
                    return null;
                })
                .list();
        return counts;
    }

    public List<LinkedBillRow> billsForOrder(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT pharmacy_id, number, payable, sold_at
                        FROM bill
                        WHERE order_id = :order AND channel = 'online'
                        ORDER BY sold_at ASC, number ASC
                        """)
                .param("order", orderId)
                .query((rs, number) -> new LinkedBillRow(
                        rs.getObject("pharmacy_id", UUID.class),
                        rs.getString("number"),
                        rs.getBigDecimal("payable"),
                        rs.getTimestamp("sold_at").toInstant()))
                .list();
    }

    private JdbcClient.StatementSpec bindAdmin(JdbcClient.StatementSpec sql, AdminFilter filter) {
        return sql.param("status", filter.status(), Types.VARCHAR)
                .param("paymentStatus", filter.paymentStatus(), Types.VARCHAR)
                .param("paymentMethod", filter.paymentMethod(), Types.VARCHAR)
                .param("deliveryType", filter.deliveryType(), Types.VARCHAR)
                .param("prescription", filter.prescription(), Types.VARCHAR)
                .param("pattern", filter.pattern(), Types.VARCHAR)
                .param("fromAt", filter.from() == null ? null : Timestamp.from(filter.from()), Types.TIMESTAMP)
                .param("toAt", filter.to() == null ? null : Timestamp.from(filter.to()), Types.TIMESTAMP);
    }

    private static String adminOrderBy(String sort) {
        if (AdminOrderRules.SORT_OLDEST.equals(sort)) {
            return " ORDER BY o.created_at ASC, o.id ASC";
        }
        if (AdminOrderRules.SORT_PAYABLE.equals(sort)) {
            return " ORDER BY o.payable DESC, o.created_at DESC, o.id DESC";
        }
        return " ORDER BY o.created_at DESC, o.id DESC";
    }

    private static AdminSummaryRow adminSummary(ResultSet row, int number) throws SQLException {
        return new AdminSummaryRow(
                row.getObject("id", UUID.class),
                row.getString("status"),
                row.getString("status_note"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("updated_at").toInstant(),
                row.getString("customer_phone"),
                row.getString("customer_name"),
                row.getString("city"),
                row.getString("pincode"),
                pharmacyNames(row.getArray("pharmacy_names")),
                row.getInt("line_count"),
                row.getBoolean("requires_prescription"),
                row.getString("delivery_type"),
                row.getString("payment_method"),
                row.getString("payment_status"),
                row.getString("coupon_code"),
                row.getBoolean("rider_assigned"),
                row.getBigDecimal("merchandise"),
                row.getBigDecimal("discount"),
                row.getBigDecimal("payable"),
                row.getString("currency"));
    }

    private static List<String> pharmacyNames(Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        Object raw = array.getArray();
        if (!(raw instanceof Object[] values)) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (Object value : values) {
            if (value != null) {
                String name = value.toString().trim();
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    public Optional<PrescriptionFile> prescriptionFile(UUID uploadId) {
        return jdbc.sql(
                        """
                        SELECT id, object_key, content_type, file_name
                        FROM prescription_upload
                        WHERE id = :id
                        """)
                .param("id", uploadId)
                .query((rs, number) -> new PrescriptionFile(
                        rs.getObject("id", UUID.class),
                        rs.getString("object_key"),
                        rs.getString("content_type"),
                        rs.getString("file_name")))
                .optional();
    }

    public List<PharmacyRow> pharmacies(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT order_id, pharmacy_id, name, distance_km, merchandise, delivery, discount, payable
                        FROM customer_order_pharmacy
                        WHERE order_id = :order
                        ORDER BY pharmacy_id
                        """)
                .param("order", orderId)
                .query(OrderStore::pharmacy)
                .list();
    }

    public List<LineRow> lines(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT order_id, product_id, name, image, qty, pharmacy_id, unit_price, line_total,
                               requires_prescription
                        FROM customer_order_line
                        WHERE order_id = :order
                        ORDER BY product_id
                        """)
                .param("order", orderId)
                .query(OrderStore::line)
                .list();
    }

    public List<EventRow> events(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT order_id, status, occurred_at
                        FROM customer_order_event
                        WHERE order_id = :order
                        ORDER BY occurred_at DESC, id DESC
                        """)
                .param("order", orderId)
                .query(OrderStore::event)
                .list();
    }

    public int advance(UUID orderId, String from, String to, Instant now) {
        return advance(orderId, from, to, null, null, now);
    }

    public int advance(UUID orderId, String from, String to, String statusNote, Instant now) {
        return advance(orderId, from, to, statusNote, null, now);
    }

    public int claim(UUID orderId, UUID riderAccountId, String looking, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status = 'RIDER_ASSIGNED',
                            rider_account_id = :rider,
                            status_note = CASE WHEN status_note = :looking THEN NULL ELSE status_note END,
                            updated_at = :now
                        WHERE id = :id AND status = 'ASSIGNING_RIDER' AND rider_account_id IS NULL
                          AND NOT EXISTS (
                            SELECT 1 FROM customer_order other
                            WHERE other.rider_account_id = :rider
                              AND other.status IN (%s)
                              AND other.id <> :id)
                        """
                                .formatted(CARRYING_STATUSES))
                .param("rider", riderAccountId)
                .param("looking", looking)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
        if (updated == 1) {
            event(orderId, "RIDER_ASSIGNED", now);
        }
        return updated;
    }

    public int advanceForRider(UUID orderId, UUID riderAccountId, String from, String to, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status = :to, updated_at = :now
                        WHERE id = :id AND status = :from AND rider_account_id = :rider
                        """)
                .param("to", to)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .param("from", from)
                .param("rider", riderAccountId)
                .update();
        if (updated == 1) {
            event(orderId, to, now);
        }
        return updated;
    }

    private int advance(UUID orderId, String from, String to, String statusNote, UUID riderAccountId, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status = :to,
                            status_note = COALESCE(:note, status_note),
                            rider_account_id = COALESCE(:rider, rider_account_id),
                            updated_at = :now
                        WHERE id = :id AND status = :from
                        """)
                .param("to", to)
                .param("note", statusNote, Types.VARCHAR)
                .param("rider", riderAccountId)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .param("from", from)
                .update();
        if (updated == 1) {
            event(orderId, to, now);
        }
        return updated;
    }

    private static OfferStop offerStop(ResultSet rs, int row) throws SQLException {
        return new OfferStop(
                rs.getString("pharmacy_name"),
                rs.getString("pharmacy_city"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getString("drop_line2"),
                rs.getString("drop_city"),
                (Double) rs.getObject("drop_lat"),
                (Double) rs.getObject("drop_lng"),
                rs.getInt("pickup_count"),
                rs.getBoolean("requires_prescription"),
                rs.getString("payment_method"));
    }

    private static Geo geo(ResultSet rs, int row) throws SQLException {
        return new Geo((Double) rs.getObject("latitude"), (Double) rs.getObject("longitude"));
    }

    private static String select(String tail) {
        return """
                SELECT o.id, o.account_id, o.address_id, o.payment_method, o.delivery_type, o.coupon_code,
                       o.prescription_upload_id, o.status, o.status_note, o.rider_account_id, o.currency,
                       o.merchandise, o.delivery, o.discount, o.tax_total, o.platform_fee, o.handling_fee,
                       o.cod_fee, o.instant_fee, o.payable, o.created_at, o.updated_at,
                       o.payment_status, o.cashfree_order_id, o.payment_session_id, o.checkout_id,
                       o.delivery_otp, o.upi_qr
                FROM customer_order o
                """
                + tail;
    }

    private static OrderRow order(ResultSet row, int number) throws SQLException {
        return new OrderRow(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getObject("address_id", UUID.class),
                row.getString("payment_method"),
                row.getString("delivery_type"),
                row.getString("coupon_code"),
                row.getObject("prescription_upload_id", UUID.class),
                row.getString("status"),
                row.getString("status_note"),
                row.getObject("rider_account_id", UUID.class),
                row.getString("currency"),
                row.getBigDecimal("merchandise"),
                row.getBigDecimal("delivery"),
                row.getBigDecimal("discount"),
                row.getBigDecimal("tax_total"),
                row.getBigDecimal("platform_fee"),
                row.getBigDecimal("handling_fee"),
                row.getBigDecimal("cod_fee"),
                row.getBigDecimal("instant_fee"),
                row.getBigDecimal("payable"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("updated_at").toInstant(),
                row.getString("payment_status"),
                row.getString("cashfree_order_id"),
                row.getString("payment_session_id"),
                row.getObject("checkout_id", UUID.class),
                row.getString("delivery_otp"),
                row.getString("upi_qr"));
    }

    private static PharmacyRow pharmacy(ResultSet row, int number) throws SQLException {
        double distance = row.getDouble("distance_km");
        Double distanceKm = row.wasNull() ? null : distance;
        return new PharmacyRow(
                row.getObject("order_id", UUID.class),
                row.getObject("pharmacy_id", UUID.class),
                row.getString("name"),
                distanceKm,
                row.getBigDecimal("merchandise"),
                row.getBigDecimal("delivery"),
                row.getBigDecimal("discount"),
                row.getBigDecimal("payable"));
    }

    private static LineRow line(ResultSet row, int number) throws SQLException {
        return new LineRow(
                row.getObject("order_id", UUID.class),
                row.getString("product_id"),
                row.getString("name"),
                row.getString("image"),
                row.getInt("qty"),
                row.getObject("pharmacy_id", UUID.class),
                row.getBigDecimal("unit_price"),
                row.getBigDecimal("line_total"),
                row.getBoolean("requires_prescription"));
    }

    private static EventRow event(ResultSet row, int number) throws SQLException {
        return new EventRow(
                row.getObject("order_id", UUID.class),
                row.getString("status"),
                row.getTimestamp("occurred_at").toInstant());
    }

    private static Integer earn(ResultSet row, int ignored) throws SQLException {
        int value = row.getInt("rider_earn_rupees");
        return row.wasNull() ? 0 : value;
    }

    public int deliveryOtpAttempts(UUID orderId) {
        return jdbc.sql("SELECT delivery_otp_attempts FROM customer_order WHERE id = :id")
                .param("id", orderId)
                .query(Integer.class)
                .single();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int noteWrongDeliveryOtp(UUID orderId) {
        jdbc.sql(
                        """
                        UPDATE customer_order
                        SET delivery_otp_attempts = delivery_otp_attempts + 1
                        WHERE id = :id
                        """)
                .param("id", orderId)
                .update();
        return deliveryOtpAttempts(orderId);
    }

    public void saveHandover(UUID orderId, String receiver, String name, Instant at) {
        jdbc.sql(
                        """
                        INSERT INTO order_handover (order_id, receiver, receiver_name, created_at)
                        VALUES (:id, :receiver, :name, :at)
                        """)
                .param("id", orderId)
                .param("receiver", receiver)
                .param("name", name, Types.VARCHAR)
                .param("at", Timestamp.from(at))
                .update();
    }

    public Optional<Handover> handover(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT receiver, receiver_name
                        FROM order_handover
                        WHERE order_id = :id
                        """)
                .param("id", orderId)
                .query((rs, number) -> new Handover(rs.getString("receiver"), rs.getString("receiver_name")))
                .optional();
    }

    public Optional<ParcelPhoto> parcelPhoto(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT object_key, content_type, file_name
                        FROM order_parcel_photo
                        WHERE order_id = :id
                        """)
                .param("id", orderId)
                .query((rs, number) -> new ParcelPhoto(
                        rs.getString("object_key"), rs.getString("content_type"), rs.getString("file_name")))
                .optional();
    }

    public void saveParcelPhoto(UUID orderId, String objectKey, String contentType, String fileName, Instant at) {
        jdbc.sql(
                        """
                        INSERT INTO order_parcel_photo (
                          order_id, object_key, content_type, file_name, created_at)
                        VALUES (:id, :key, :type, :name, :at)
                        ON CONFLICT (order_id) DO UPDATE
                          SET object_key = EXCLUDED.object_key,
                              content_type = EXCLUDED.content_type,
                              file_name = EXCLUDED.file_name,
                              created_at = EXCLUDED.created_at
                        """)
                .param("id", orderId)
                .param("key", objectKey)
                .param("type", contentType)
                .param("name", fileName)
                .param("at", Timestamp.from(at))
                .update();
    }
}
