package in.medmate.pharmacy_server.riders.store;

import in.medmate.pharmacy_server.riders.RiderDocumentSlot;
import in.medmate.pharmacy_server.riders.RiderPartnerType;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.RiderVerificationStatus;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class RiderStore {

    private final JdbcClient jdbc;

    public RiderStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ListedRider(ProfileRow profile, long completedOrders) {}

    public record ProfileRow(
            UUID accountId,
            RiderPartnerType partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber,
            RiderVerificationStatus status,
            boolean online,
            Instant submittedAt,
            Instant reviewedAt,
            String reviewComment,
            UUID reviewerAccountId,
            String phone,
            RiderRules.Onboarding onboarding) {}

    public record DocumentRow(
            RiderDocumentSlot slot, String fileName, String contentType, String objectKey, Instant createdAt) {}

    public record PhotoRow(
            UUID id,
            int sortOrder,
            String fileName,
            String contentType,
            String objectKey,
            double latitude,
            double longitude,
            Instant createdAt) {}

    public Optional<ProfileRow> find(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT p.account_id, p.partner_type, p.name, p.whatsapp_number, p.email,
                               p.aadhaar_number, p.pan_number, p.driving_licence_number,
                               p.registration_certificate_number, p.verification_status, p.online,
                               p.submitted_at, p.reviewed_at, p.review_comment, p.reviewer_account_id,
                               a.phone, p.date_of_birth, p.emergency_phone, p.referral_code,
                               p.police_consent, p.payout_kind, p.account_holder, p.account_number,
                               p.ifsc, p.upi_id, p.payout_accepted
                        FROM rider_profile p
                        JOIN account a ON a.id = p.account_id
                        WHERE p.account_id = :account
                        """)
                .param("account", accountId)
                .query(RiderStore::profile)
                .optional();
    }

    public void ensure(UUID accountId, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO rider_profile (
                          account_id, verification_status, online, created_at, updated_at)
                        VALUES (:account, 'incomplete', FALSE, :now, :now)
                        ON CONFLICT (account_id) DO NOTHING
                        """)
                .param("account", accountId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void saveProfile(UUID accountId, RiderRules.Values values, Instant now) {
        RiderRules.Onboarding onboarding =
                values.onboarding() == null ? RiderRules.Onboarding.empty() : values.onboarding();
        jdbc.sql(
                        """
                        UPDATE rider_profile
                        SET partner_type = :partner,
                            name = :name,
                            whatsapp_number = :whatsapp,
                            email = :email,
                            aadhaar_number = :aadhaar,
                            pan_number = :pan,
                            driving_licence_number = :licence,
                            registration_certificate_number = :registration,
                            date_of_birth = :dob,
                            emergency_phone = :emergency,
                            referral_code = :referral,
                            police_consent = :consent,
                            payout_kind = :payoutKind,
                            account_holder = :holder,
                            account_number = :accountNumber,
                            ifsc = :ifsc,
                            upi_id = :upi,
                            payout_accepted = :accepted,
                            updated_at = :now
                        WHERE account_id = :account
                        """)
                .param("account", accountId)
                .param(
                        "partner",
                        values.partnerType() == null
                                ? null
                                : values.partnerType().wire(),
                        Types.VARCHAR)
                .param("name", values.name(), Types.VARCHAR)
                .param("whatsapp", values.whatsappNumber(), Types.VARCHAR)
                .param("email", values.email(), Types.VARCHAR)
                .param("aadhaar", values.aadhaarNumber(), Types.VARCHAR)
                .param("pan", values.panNumber(), Types.VARCHAR)
                .param("licence", values.drivingLicenceNumber(), Types.VARCHAR)
                .param("registration", values.registrationCertificateNumber(), Types.VARCHAR)
                .param("dob", sqlDate(onboarding.dateOfBirth()), Types.DATE)
                .param("emergency", onboarding.emergencyPhone(), Types.VARCHAR)
                .param("referral", onboarding.referralCode(), Types.VARCHAR)
                .param("consent", onboarding.policeConsent())
                .param("payoutKind", onboarding.payoutKind(), Types.VARCHAR)
                .param("holder", onboarding.accountHolder(), Types.VARCHAR)
                .param("accountNumber", onboarding.accountNumber(), Types.VARCHAR)
                .param("ifsc", onboarding.ifsc(), Types.VARCHAR)
                .param("upi", onboarding.upiId(), Types.VARCHAR)
                .param("accepted", onboarding.payoutAccepted())
                .param("now", Timestamp.from(now))
                .update();
    }

    public void markPending(UUID accountId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE rider_profile
                        SET verification_status = 'pending',
                            submitted_at = :now,
                            review_comment = CASE
                                WHEN verification_status = 'rejected' THEN NULL
                                ELSE review_comment END,
                            reviewed_at = CASE
                                WHEN verification_status = 'rejected' THEN NULL
                                ELSE reviewed_at END,
                            updated_at = :now
                        WHERE account_id = :account
                          AND verification_status IN ('incomplete', 'rejected')
                        """)
                .param("account", accountId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<UUID> onlineApproved() {
        return jdbc.sql(
                        """
                        SELECT account_id FROM rider_profile
                        WHERE online = TRUE AND verification_status = 'approved'
                        """)
                .query((rs, row) -> rs.getObject("account_id", UUID.class))
                .list();
    }

    public void markOffline(List<UUID> accountIds, Instant now) {
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }
        String ids = accountIds.stream()
                .map(UUID::toString)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
        jdbc.sql(
                        """
                        UPDATE rider_profile
                        SET online = FALSE, updated_at = :now
                        WHERE account_id = ANY(CAST(string_to_array(:ids, ',') AS uuid[]))
                        """)
                .param("ids", ids)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void setOnline(UUID accountId, boolean online, Instant now) {
        jdbc.sql(
                        """
                        UPDATE rider_profile
                        SET online = :online, updated_at = :now
                        WHERE account_id = :account
                        """)
                .param("account", accountId)
                .param("online", online)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void review(
            UUID accountId, RiderVerificationStatus status, String comment, UUID reviewerAccountId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE rider_profile
                        SET verification_status = :status,
                            review_comment = :comment,
                            reviewer_account_id = :reviewer,
                            reviewed_at = :now,
                            online = CASE WHEN :status = 'rejected' THEN FALSE ELSE online END,
                            updated_at = :now
                        WHERE account_id = :account
                        """)
                .param("account", accountId)
                .param("status", status.wire())
                .param("comment", comment, Types.VARCHAR)
                .param("reviewer", reviewerAccountId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<DocumentRow> documents(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT slot, file_name, content_type, object_key, created_at
                        FROM rider_document
                        WHERE account_id = :account
                        ORDER BY slot
                        """)
                .param("account", accountId)
                .query(RiderStore::document)
                .list();
    }

    public Optional<DocumentRow> document(UUID accountId, RiderDocumentSlot slot) {
        return jdbc.sql(
                        """
                        SELECT slot, file_name, content_type, object_key, created_at
                        FROM rider_document
                        WHERE account_id = :account AND slot = :slot
                        """)
                .param("account", accountId)
                .param("slot", slot.wire())
                .query(RiderStore::document)
                .optional();
    }

    public void insertDocument(
            UUID accountId,
            RiderDocumentSlot slot,
            String fileName,
            String contentType,
            String objectKey,
            Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO rider_document (
                          account_id, slot, file_name, content_type, object_key, created_at)
                        VALUES (:account, :slot, :fileName, :contentType, :objectKey, :now)
                        ON CONFLICT (account_id, slot) DO UPDATE SET
                          file_name = EXCLUDED.file_name,
                          content_type = EXCLUDED.content_type,
                          object_key = EXCLUDED.object_key,
                          created_at = EXCLUDED.created_at
                        """)
                .param("account", accountId)
                .param("slot", slot.wire())
                .param("fileName", fileName)
                .param("contentType", contentType)
                .param("objectKey", objectKey)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<PhotoRow> photos(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT id, sort_order, file_name, content_type, object_key, latitude, longitude, created_at
                        FROM rider_photo
                        WHERE account_id = :account
                        ORDER BY sort_order
                        """)
                .param("account", accountId)
                .query(RiderStore::photo)
                .list();
    }

    public Optional<PhotoRow> photo(UUID accountId, UUID photoId) {
        return jdbc.sql(
                        """
                        SELECT id, sort_order, file_name, content_type, object_key, latitude, longitude, created_at
                        FROM rider_photo
                        WHERE account_id = :account AND id = :id
                        """)
                .param("account", accountId)
                .param("id", photoId)
                .query(RiderStore::photo)
                .optional();
    }

    public void deletePhotos(UUID accountId) {
        jdbc.sql("DELETE FROM rider_photo WHERE account_id = :account")
                .param("account", accountId)
                .update();
    }

    public void insertPhoto(
            UUID id,
            UUID accountId,
            int sortOrder,
            String fileName,
            String contentType,
            String objectKey,
            double latitude,
            double longitude,
            Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO rider_photo (
                          id, account_id, sort_order, file_name, content_type, object_key,
                          latitude, longitude, created_at)
                        VALUES (
                          :id, :account, :sort, :fileName, :contentType, :objectKey,
                          :latitude, :longitude, :now)
                        """)
                .param("id", id)
                .param("account", accountId)
                .param("sort", sortOrder)
                .param("fileName", fileName)
                .param("contentType", contentType)
                .param("objectKey", objectKey)
                .param("latitude", latitude)
                .param("longitude", longitude)
                .param("now", Timestamp.from(now))
                .update();
    }

    public Optional<ProfileRow> findRiderAccount(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT a.id AS account_id, NULL::text AS partner_type, NULL::text AS name,
                               NULL::text AS whatsapp_number, NULL::text AS email, NULL::text AS aadhaar_number,
                               NULL::text AS pan_number, NULL::text AS driving_licence_number,
                               NULL::text AS registration_certificate_number,
                               'incomplete' AS verification_status, FALSE AS online,
                               NULL::timestamptz AS submitted_at, NULL::timestamptz AS reviewed_at,
                               NULL::text AS review_comment, NULL::uuid AS reviewer_account_id, a.phone,
                               NULL::date AS date_of_birth, NULL::text AS emergency_phone,
                               NULL::text AS referral_code, FALSE AS police_consent, NULL::text AS payout_kind,
                               NULL::text AS account_holder, NULL::text AS account_number, NULL::text AS ifsc,
                               NULL::text AS upi_id, FALSE AS payout_accepted
                        FROM account a
                        WHERE a.id = :account AND a.account_type = 'rider'
                        """)
                .param("account", accountId)
                .query(RiderStore::profile)
                .optional();
    }

    public List<ListedRider> list(List<String> statuses, int limit, int offset) {
        return jdbc.sql(
                        """
                        SELECT a.id AS account_id, p.partner_type, p.name, p.whatsapp_number, p.email,
                               p.aadhaar_number, p.pan_number, p.driving_licence_number,
                               p.registration_certificate_number,
                               COALESCE(p.verification_status, 'incomplete') AS verification_status,
                               COALESCE(p.online, FALSE) AS online,
                               p.submitted_at, p.reviewed_at, p.review_comment, p.reviewer_account_id,
                               a.phone, p.date_of_birth, p.emergency_phone, p.referral_code,
                               COALESCE(p.police_consent, FALSE) AS police_consent,
                               p.payout_kind, p.account_holder, p.account_number,
                               p.ifsc, p.upi_id, COALESCE(p.payout_accepted, FALSE) AS payout_accepted,
                               COALESCE(delivered.completed_orders, 0) AS completed_orders
                        FROM account a
                        LEFT JOIN rider_profile p ON p.account_id = a.id
                        LEFT JOIN (
                          SELECT rider_account_id, COUNT(*) AS completed_orders
                          FROM customer_order
                          WHERE status = 'DELIVERED' AND rider_account_id IS NOT NULL
                          GROUP BY rider_account_id
                        ) delivered ON delivered.rider_account_id = a.id
                        WHERE a.account_type = 'rider'
                          AND COALESCE(p.verification_status, 'incomplete') IN (:statuses)
                        ORDER BY completed_orders DESC, p.submitted_at DESC NULLS LAST, a.id
                        LIMIT :limit OFFSET :offset
                        """)
                .param("statuses", statuses)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> new ListedRider(profile(rs, row), rs.getLong("completed_orders")))
                .list();
    }

    public long count(List<String> statuses) {
        return jdbc.sql(
                        """
                        SELECT COUNT(*)
                        FROM account a
                        LEFT JOIN rider_profile p ON p.account_id = a.id
                        WHERE a.account_type = 'rider'
                          AND COALESCE(p.verification_status, 'incomplete') IN (:statuses)
                        """)
                .param("statuses", statuses)
                .query(Long.class)
                .single();
    }

    public Map<RiderDocumentSlot, Boolean> documentFlags(UUID accountId) {
        Map<RiderDocumentSlot, Boolean> flags = new EnumMap<>(RiderDocumentSlot.class);
        for (RiderDocumentSlot slot : RiderDocumentSlot.values()) {
            flags.put(slot, false);
        }
        for (DocumentRow row : documents(accountId)) {
            flags.put(row.slot(), true);
        }
        return flags;
    }

    private static ProfileRow profile(ResultSet rs, int rowNum) throws SQLException {
        return new ProfileRow(
                rs.getObject("account_id", UUID.class),
                RiderPartnerType.parse(rs.getString("partner_type")),
                rs.getString("name"),
                rs.getString("whatsapp_number"),
                rs.getString("email"),
                rs.getString("aadhaar_number"),
                rs.getString("pan_number"),
                rs.getString("driving_licence_number"),
                rs.getString("registration_certificate_number"),
                RiderVerificationStatus.parse(rs.getString("verification_status")),
                rs.getBoolean("online"),
                instant(rs, "submitted_at"),
                instant(rs, "reviewed_at"),
                rs.getString("review_comment"),
                rs.getObject("reviewer_account_id", UUID.class),
                rs.getString("phone"),
                onboarding(rs));
    }

    private static RiderRules.Onboarding onboarding(ResultSet rs) throws SQLException {
        Date dob = rs.getDate("date_of_birth");
        return new RiderRules.Onboarding(
                dob == null ? null : dob.toLocalDate(),
                rs.getString("emergency_phone"),
                rs.getString("referral_code"),
                rs.getBoolean("police_consent"),
                rs.getString("payout_kind"),
                rs.getString("account_holder"),
                rs.getString("account_number"),
                rs.getString("ifsc"),
                rs.getString("upi_id"),
                rs.getBoolean("payout_accepted"));
    }

    private static Date sqlDate(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    private static DocumentRow document(ResultSet rs, int rowNum) throws SQLException {
        return new DocumentRow(
                RiderDocumentSlot.parse(rs.getString("slot")),
                rs.getString("file_name"),
                rs.getString("content_type"),
                rs.getString("object_key"),
                instant(rs, "created_at"));
    }

    private static PhotoRow photo(ResultSet rs, int rowNum) throws SQLException {
        return new PhotoRow(
                rs.getObject("id", UUID.class),
                rs.getInt("sort_order"),
                rs.getString("file_name"),
                rs.getString("content_type"),
                rs.getString("object_key"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
