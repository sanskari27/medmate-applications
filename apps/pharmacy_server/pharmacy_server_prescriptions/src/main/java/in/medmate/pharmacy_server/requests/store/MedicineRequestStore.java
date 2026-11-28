package in.medmate.pharmacy_server.requests.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class MedicineRequestStore {

    private final JdbcClient jdbc;

    public MedicineRequestStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record RequestRow(
            UUID id,
            UUID accountId,
            String customerPhone,
            String name,
            String details,
            int qty,
            String prescription,
            UUID prescriptionUploadId,
            String timing,
            Instant neededAt,
            UUID addressId,
            String addressLine,
            String phone,
            String note,
            String status,
            String rejectionReason,
            String productId,
            String productName,
            Instant reviewedAt,
            Instant createdAt) {}

    public void insert(RequestRow row) {
        jdbc.sql(
                        """
                        INSERT INTO medicine_request (
                          id, account_id, name, details, qty, prescription, prescription_upload_id, timing, needed_at,
                          address_id, address_line, phone, note, status, created_at)
                        VALUES (
                          :id, :account, :name, :details, :qty, :prescription, :upload, :timing, :needed,
                          :address, :line, :phone, :note, 'pending', :created)
                        """)
                .param("id", row.id())
                .param("account", row.accountId())
                .param("name", row.name())
                .param("details", row.details())
                .param("qty", row.qty())
                .param("prescription", row.prescription())
                .param("upload", row.prescriptionUploadId())
                .param("timing", row.timing())
                .param("needed", stamp(row.neededAt()))
                .param("address", row.addressId())
                .param("line", row.addressLine())
                .param("phone", row.phone())
                .param("note", row.note())
                .param("created", Timestamp.from(row.createdAt()))
                .update();
    }

    public Optional<RequestRow> find(UUID id) {
        return jdbc.sql(select("WHERE r.id = :id"))
                .param("id", id)
                .query(MedicineRequestStore::row)
                .optional();
    }

    public Optional<RequestRow> lock(UUID id) {
        return jdbc.sql(select("WHERE r.id = :id FOR UPDATE OF r"))
                .param("id", id)
                .query(MedicineRequestStore::row)
                .optional();
    }

    public List<RequestRow> listForAccount(UUID accountId) {
        return jdbc.sql(select("WHERE r.account_id = :account ORDER BY r.created_at DESC, r.id DESC LIMIT 100"))
                .param("account", accountId)
                .query(MedicineRequestStore::row)
                .list();
    }

    public List<RequestRow> list(String status) {
        String filter = status == null
                ? "ORDER BY r.created_at DESC, r.id DESC LIMIT 100"
                : "WHERE r.status = :status ORDER BY r.created_at DESC, r.id DESC LIMIT 100";
        var query = jdbc.sql(select(filter));
        if (status != null) {
            query.param("status", status);
        }
        return query.query(MedicineRequestStore::row).list();
    }

    public int complete(UUID id, UUID reviewerId, String productId, String productName, Instant reviewedAt) {
        return jdbc.sql(
                        """
                        UPDATE medicine_request
                        SET status = 'completed',
                            product_id = :product,
                            product_name = :productName,
                            reviewer_account_id = :reviewer,
                            reviewed_at = :reviewed
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("product", productId)
                .param("productName", productName)
                .param("reviewer", reviewerId)
                .param("reviewed", Timestamp.from(reviewedAt))
                .update();
    }

    public int reject(UUID id, UUID reviewerId, String reason, Instant reviewedAt) {
        return jdbc.sql(
                        """
                        UPDATE medicine_request
                        SET status = 'rejected',
                            rejection_reason = :reason,
                            reviewer_account_id = :reviewer,
                            reviewed_at = :reviewed
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("reviewer", reviewerId)
                .param("reason", reason)
                .param("reviewed", Timestamp.from(reviewedAt))
                .update();
    }

    public int cancel(UUID id) {
        return jdbc.sql(
                        """
                        UPDATE medicine_request
                        SET status = 'cancelled'
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .update();
    }

    private static String select(String tail) {
        return """
                SELECT r.id, r.account_id, a.phone AS customer_phone, r.name, r.details, r.qty, r.prescription,
                       r.prescription_upload_id, r.timing, r.needed_at, r.address_id, r.address_line,
                       r.phone AS contact_phone, r.note, r.status, r.rejection_reason, r.product_id, r.product_name,
                       r.reviewed_at, r.created_at
                FROM medicine_request r
                JOIN account a ON a.id = r.account_id
                """
                + tail;
    }

    private static RequestRow row(ResultSet result, int number) throws SQLException {
        return new RequestRow(
                result.getObject("id", UUID.class),
                result.getObject("account_id", UUID.class),
                result.getString("customer_phone"),
                result.getString("name"),
                result.getString("details"),
                result.getInt("qty"),
                result.getString("prescription"),
                result.getObject("prescription_upload_id", UUID.class),
                result.getString("timing"),
                instant(result, "needed_at"),
                result.getObject("address_id", UUID.class),
                result.getString("address_line"),
                result.getString("contact_phone"),
                result.getString("note"),
                result.getString("status"),
                result.getString("rejection_reason"),
                result.getString("product_id"),
                result.getString("product_name"),
                instant(result, "reviewed_at"),
                result.getTimestamp("created_at").toInstant());
    }

    private static Instant instant(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Timestamp stamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
