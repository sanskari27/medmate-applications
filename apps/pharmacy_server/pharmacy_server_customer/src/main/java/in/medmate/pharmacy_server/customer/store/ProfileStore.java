package in.medmate.pharmacy_server.customer.store;

import in.medmate.pharmacy_server.customer.PrivacyRules;
import in.medmate.pharmacy_server.customer.ProfileRules;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class ProfileStore {

    private final JdbcClient jdbc;

    public ProfileStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ProfileRow(
            String email,
            LocalDate birthday,
            String gender,
            String bloodGroup,
            String allergies,
            String allergyNote,
            String emergencyName,
            String emergencyPhone) {}

    public Optional<ProfileRow> find(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT email, birthday, gender, blood_group, allergies, allergy_note,
                               emergency_name, emergency_phone
                        FROM customer_profile WHERE account_id = :account
                        """)
                .param("account", accountId)
                .query(ProfileStore::row)
                .optional();
    }

    public void save(UUID accountId, ProfileRules.Values values, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO customer_profile (
                          account_id, email, birthday, gender, blood_group, allergies, allergy_note,
                          emergency_name, emergency_phone, updated_at)
                        VALUES (
                          :account, :email, :birthday, :gender, :blood, :allergies, :note,
                          :emergencyName, :emergencyPhone, :now)
                        ON CONFLICT (account_id) DO UPDATE SET
                          email = :email, birthday = :birthday, gender = :gender, blood_group = :blood,
                          allergies = :allergies, allergy_note = :note, emergency_name = :emergencyName,
                          emergency_phone = :emergencyPhone, updated_at = :now
                        """)
                .param("account", accountId)
                .param("email", values.email(), Types.VARCHAR)
                .param("birthday", values.birthday() == null ? null : Date.valueOf(values.birthday()), Types.DATE)
                .param("gender", values.gender(), Types.VARCHAR)
                .param("blood", values.bloodGroup(), Types.VARCHAR)
                .param("allergies", ProfileRules.join(values.allergies()), Types.VARCHAR)
                .param("note", values.allergyNote(), Types.VARCHAR)
                .param("emergencyName", values.emergencyName(), Types.VARCHAR)
                .param("emergencyPhone", values.emergencyPhone(), Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .update();
    }

    public record PrivacyRow(
            boolean location,
            boolean notifications,
            boolean camera,
            boolean health,
            boolean usage,
            boolean offers,
            boolean payments) {}

    public Optional<PrivacyRow> findPrivacy(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT location, notifications, camera, health, usage, offers, payments
                        FROM customer_privacy WHERE account_id = :account
                        """)
                .param("account", accountId)
                .query(ProfileStore::privacy)
                .optional();
    }

    public void savePrivacy(UUID accountId, PrivacyRules.Values values, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO customer_privacy (
                          account_id, location, notifications, camera, health, usage, offers, payments, updated_at)
                        VALUES (
                          :account, :location, :notifications, :camera, :health, :usage, :offers, :payments, :now)
                        ON CONFLICT (account_id) DO UPDATE SET
                          location = :location, notifications = :notifications, camera = :camera,
                          health = :health, usage = :usage, offers = :offers, payments = :payments, updated_at = :now
                        """)
                .param("account", accountId)
                .param("location", values.location())
                .param("notifications", values.notifications())
                .param("camera", values.camera())
                .param("health", values.health())
                .param("usage", values.usage())
                .param("offers", values.offers())
                .param("payments", values.payments())
                .param("now", Timestamp.from(now))
                .update();
    }

    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM customer_privacy WHERE account_id = :account")
                .param("account", accountId)
                .update();
        jdbc.sql("DELETE FROM customer_profile WHERE account_id = :account")
                .param("account", accountId)
                .update();
    }

    public void insertInterest(UUID id, UUID accountId, String pharmacyName, String area, String phone, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO customer_partner_interest (id, account_id, pharmacy_name, area, phone, created_at)
                        VALUES (:id, :account, :name, :area, :phone, :now)
                        """)
                .param("id", id)
                .param("account", accountId)
                .param("name", pharmacyName)
                .param("area", area)
                .param("phone", phone)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static ProfileRow row(ResultSet rs, int ignored) throws SQLException {
        Date birthday = rs.getDate("birthday");
        return new ProfileRow(
                rs.getString("email"),
                birthday == null ? null : birthday.toLocalDate(),
                rs.getString("gender"),
                rs.getString("blood_group"),
                rs.getString("allergies"),
                rs.getString("allergy_note"),
                rs.getString("emergency_name"),
                rs.getString("emergency_phone"));
    }

    private static PrivacyRow privacy(ResultSet rs, int ignored) throws SQLException {
        return new PrivacyRow(
                rs.getBoolean("location"),
                rs.getBoolean("notifications"),
                rs.getBoolean("camera"),
                rs.getBoolean("health"),
                rs.getBoolean("usage"),
                rs.getBoolean("offers"),
                rs.getBoolean("payments"));
    }
}
