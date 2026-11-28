package in.medmate.pharmacy_server.prescriptions.store;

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
public class PrescriptionStore {

    private final JdbcClient jdbc;

    public PrescriptionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record UploadRow(
            UUID id,
            UUID accountId,
            String customerPhone,
            String objectKey,
            String contentType,
            String fileName,
            String status,
            String rejectionReason,
            Instant reviewedAt,
            Instant createdAt) {}

    public record LineRow(String productId, String name, int qty) {}

    public void insert(
            UUID id, UUID accountId, String objectKey, String contentType, String fileName, Instant createdAt) {
        jdbc.sql(
                        """
                        INSERT INTO prescription_upload (
                          id, account_id, object_key, content_type, file_name, status, created_at)
                        VALUES (:id, :account, :key, :type, :name, 'pending', :created)
                        """)
                .param("id", id)
                .param("account", accountId)
                .param("key", objectKey)
                .param("type", contentType)
                .param("name", fileName)
                .param("created", Timestamp.from(createdAt))
                .update();
    }

    public Optional<UploadRow> find(UUID id) {
        return jdbc.sql(select("WHERE u.id = :id"))
                .param("id", id)
                .query(PrescriptionStore::upload)
                .optional();
    }

    public Optional<UploadRow> lock(UUID id) {
        return jdbc.sql(select("WHERE u.id = :id FOR UPDATE OF u"))
                .param("id", id)
                .query(PrescriptionStore::upload)
                .optional();
    }

    public List<UploadRow> listForAccount(UUID accountId) {
        return jdbc.sql(select("WHERE u.account_id = :account ORDER BY u.created_at DESC, u.id DESC LIMIT 100"))
                .param("account", accountId)
                .query(PrescriptionStore::upload)
                .list();
    }

    public List<UploadRow> list(String status) {
        String filter = status == null
                ? "ORDER BY u.created_at DESC, u.id DESC LIMIT 100"
                : "WHERE u.status = :status ORDER BY u.created_at DESC, u.id DESC LIMIT 100";
        var query = jdbc.sql(select(filter));
        if (status != null) {
            query.param("status", status);
        }
        return query.query(PrescriptionStore::upload).list();
    }

    public int approve(UUID id, UUID reviewerId, Instant reviewedAt) {
        return jdbc.sql(
                        """
                        UPDATE prescription_upload
                        SET status = 'approved', reviewer_account_id = :reviewer, reviewed_at = :reviewed
                        WHERE id = :id AND status = 'pending'
                        """)
                .param("id", id)
                .param("reviewer", reviewerId)
                .param("reviewed", Timestamp.from(reviewedAt))
                .update();
    }

    public int reject(UUID id, UUID reviewerId, String reason, Instant reviewedAt) {
        return jdbc.sql(
                        """
                        UPDATE prescription_upload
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

    public void insertLine(UUID prescriptionId, String productId, String name, int qty) {
        jdbc.sql(
                        """
                        INSERT INTO prescription_upload_line (id, prescription_id, product_id, name, qty)
                        VALUES (:id, :prescription, :product, :name, :qty)
                        """)
                .param("id", UUID.randomUUID())
                .param("prescription", prescriptionId)
                .param("product", productId)
                .param("name", name)
                .param("qty", qty)
                .update();
    }

    public List<LineRow> lines(UUID prescriptionId) {
        return jdbc.sql(
                        """
                        SELECT product_id, name, qty
                        FROM prescription_upload_line
                        WHERE prescription_id = :id
                        ORDER BY name, product_id
                        """)
                .param("id", prescriptionId)
                .query((row, number) ->
                        new LineRow(row.getString("product_id"), row.getString("name"), row.getInt("qty")))
                .list();
    }

    public void delete(UUID id) {
        jdbc.sql("DELETE FROM prescription_upload WHERE id = :id")
                .param("id", id)
                .update();
    }

    private static String select(String tail) {
        return """
                SELECT u.id, u.account_id, a.phone, u.object_key, u.content_type, u.file_name, u.status,
                       u.rejection_reason, u.reviewed_at, u.created_at
                FROM prescription_upload u
                JOIN account a ON a.id = u.account_id
                """
                + tail;
    }

    private static UploadRow upload(ResultSet row, int number) throws SQLException {
        Timestamp reviewed = row.getTimestamp("reviewed_at");
        return new UploadRow(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getString("phone"),
                row.getString("object_key"),
                row.getString("content_type"),
                row.getString("file_name"),
                row.getString("status"),
                row.getString("rejection_reason"),
                reviewed == null ? null : reviewed.toInstant(),
                row.getTimestamp("created_at").toInstant());
    }
}
