package in.medmate.clinic_server.identity;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod"})
public class ClinicStore {

    private final JdbcClient jdbc;

    public ClinicStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ClinicRow(UUID id, UUID ownerAccountId, VerificationStatus status, String name) {}

    public void insertClinic(UUID id, UUID ownerAccountId, Instant now) {
        // shortcut: clinic is approved at signup, add a review flow when applications exist
        jdbc.sql(
                        """
                        INSERT INTO clinic (id, owner_account_id, verification_status, created_at)
                        VALUES (:id, :owner, 'approved', :created)
                        """)
                .param("id", id)
                .param("owner", ownerAccountId)
                .param("created", Timestamp.from(now))
                .update();
    }

    public Optional<ClinicRow> findByOwner(UUID ownerAccountId) {
        return jdbc.sql(
                        """
                        SELECT id, owner_account_id, verification_status, name
                        FROM clinic WHERE owner_account_id = :owner
                        """)
                .param("owner", ownerAccountId)
                .query((rs, row) -> clinic(rs))
                .optional();
    }

    public Optional<UUID> membership(UUID accountId) {
        return jdbc.sql("SELECT clinic_id FROM clinic_membership WHERE account_id = :id")
                .param("id", accountId)
                .query(UUID.class)
                .optional();
    }

    public Optional<ClinicRow> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, owner_account_id, verification_status, name
                        FROM clinic WHERE id = :id
                        """)
                .param("id", id)
                .query((rs, row) -> clinic(rs))
                .optional();
    }

    private static ClinicRow clinic(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ClinicRow(
                rs.getObject("id", UUID.class),
                rs.getObject("owner_account_id", UUID.class),
                VerificationStatus.parse(rs.getString("verification_status")),
                rs.getString("name"));
    }
}
