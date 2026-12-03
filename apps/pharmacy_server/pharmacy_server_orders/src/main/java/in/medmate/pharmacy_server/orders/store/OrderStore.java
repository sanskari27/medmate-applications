package in.medmate.pharmacy_server.orders.store;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
            String paymentSessionId) {}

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

    public record CustomerRef(UUID accountId, String phone, String displayName) {}

    public void insert(OrderRow order) {
        jdbc.sql(
                        """
                        INSERT INTO customer_order (
                          id, account_id, address_id, payment_method, delivery_type, coupon_code,
                          prescription_upload_id, status, status_note, rider_account_id, currency,
                          merchandise, delivery, discount, tax_total, platform_fee, handling_fee,
                          cod_fee, instant_fee, payable, created_at, updated_at,
                          payment_status, cashfree_order_id, payment_session_id)
                        VALUES (:id, :account, :address, :payment, :deliveryType, :coupon, :prescription,
                          :status, :note, :rider, :currency, :merchandise, :delivery, :discount, :tax,
                          :platform, :handling, :cod, :instant, :payable, :created, :updated,
                          :paymentStatus, :cashfreeOrder, :paymentSession)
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
        return jdbc.sql(
                        select(
                                """
                        WHERE o.rider_account_id = :rider
                          AND o.status IN ('RIDER_ASSIGNED', 'RIDER_ON_THE_WAY')
                        ORDER BY o.updated_at DESC, o.id DESC
                        LIMIT 100
                        """))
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

    public int claim(UUID orderId, UUID riderAccountId, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE customer_order
                        SET status = 'RIDER_ASSIGNED', rider_account_id = :rider, updated_at = :now
                        WHERE id = :id AND status = 'ASSIGNING_RIDER' AND rider_account_id IS NULL
                        """)
                .param("rider", riderAccountId)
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

    private static String select(String tail) {
        return """
                SELECT o.id, o.account_id, o.address_id, o.payment_method, o.delivery_type, o.coupon_code,
                       o.prescription_upload_id, o.status, o.status_note, o.rider_account_id, o.currency,
                       o.merchandise, o.delivery, o.discount, o.tax_total, o.platform_fee, o.handling_fee,
                       o.cod_fee, o.instant_fee, o.payable, o.created_at, o.updated_at,
                       o.payment_status, o.cashfree_order_id, o.payment_session_id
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
                row.getString("payment_session_id"));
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
}
