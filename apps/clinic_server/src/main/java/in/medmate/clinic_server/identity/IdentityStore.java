package in.medmate.clinic_server.identity;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "it"})
public class IdentityStore {

    private final JdbcTemplate jdbc;

    public IdentityStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AccountPrincipal> findByPhone(String phone) {
        return one(
                """
                SELECT a.id, a.phone, a.email, a.display_name, a.account_type, a.role, a.master_id, a.disabled,
                       EXISTS (SELECT 1 FROM pin_credential p WHERE p.account_id = a.id) AS pin_configured
                FROM account a
                WHERE a.phone = ?
                """,
                phone);
    }

    public Optional<AccountPrincipal> findByEmail(String email) {
        return one(
                """
                SELECT a.id, a.phone, a.email, a.display_name, a.account_type, a.role, a.master_id, a.disabled,
                       EXISTS (SELECT 1 FROM pin_credential p WHERE p.account_id = a.id) AS pin_configured
                FROM account a
                WHERE a.email = ?
                """,
                email);
    }

    public Optional<AccountPrincipal> findById(UUID id) {
        return one(
                """
                SELECT a.id, a.phone, a.email, a.display_name, a.account_type, a.role, a.master_id, a.disabled,
                       EXISTS (SELECT 1 FROM pin_credential p WHERE p.account_id = a.id) AS pin_configured
                FROM account a
                WHERE a.id = ?
                """,
                id);
    }

    public void insertAccount(
            UUID id,
            String phone,
            String email,
            String displayName,
            AccountType type,
            UserRole role,
            UUID masterId,
            Instant now) {
        jdbc.update(
                """
                INSERT INTO account (id, phone, email, display_name, account_type, role, master_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                phone,
                email,
                displayName,
                type.wire(),
                role == null ? null : role.wire(),
                masterId,
                Timestamp.from(now));
    }

    public Optional<OtpRow> findOtp(String phone, OtpPurpose purpose) {
        return jdbc
                .query(
                        """
                        SELECT code_hash, display_name, email, expires_at, attempts
                        FROM otp_challenge
                        WHERE phone = ? AND purpose = ?
                        """,
                        (rs, row) -> new OtpRow(
                                rs.getString("code_hash"),
                                rs.getString("display_name"),
                                rs.getString("email"),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getInt("attempts")),
                        phone,
                        purpose.wire())
                .stream()
                .findFirst();
    }

    public void upsertOtp(
            String phone,
            OtpPurpose purpose,
            String codeHash,
            String displayName,
            String email,
            OtpMachine.State state) {
        jdbc.update("DELETE FROM otp_challenge WHERE phone = ? AND purpose = ?", phone, purpose.wire());
        jdbc.update(
                """
                INSERT INTO otp_challenge (phone, purpose, code_hash, display_name, email, expires_at, attempts)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                phone,
                purpose.wire(),
                codeHash,
                displayName,
                email,
                Timestamp.from(state.expiresAt()),
                state.attempts());
    }

    public void incrementOtpAttempts(String phone, OtpPurpose purpose) {
        jdbc.update(
                "UPDATE otp_challenge SET attempts = attempts + 1 WHERE phone = ? AND purpose = ?",
                phone,
                purpose.wire());
    }

    public void deleteOtp(String phone, OtpPurpose purpose) {
        jdbc.update("DELETE FROM otp_challenge WHERE phone = ? AND purpose = ?", phone, purpose.wire());
    }

    public void upsertPin(UUID accountId, String pinHash, Instant now) {
        jdbc.update("DELETE FROM pin_credential WHERE account_id = ?", accountId);
        jdbc.update(
                "INSERT INTO pin_credential (account_id, pin_hash, updated_at) VALUES (?, ?, ?)",
                accountId,
                pinHash,
                Timestamp.from(now));
    }

    public Optional<String> findPinHash(UUID accountId) {
        return jdbc
                .query(
                        "SELECT pin_hash FROM pin_credential WHERE account_id = ?",
                        (rs, row) -> rs.getString("pin_hash"),
                        accountId)
                .stream()
                .findFirst();
    }

    public void insertRefresh(String tokenHash, UUID accountId, Instant expiresAt) {
        jdbc.update(
                "INSERT INTO refresh_session (token_hash, account_id, expires_at) VALUES (?, ?, ?)",
                tokenHash,
                accountId,
                Timestamp.from(expiresAt));
    }

    public Optional<RefreshRow> findRefresh(String tokenHash) {
        return jdbc
                .query(
                        "SELECT account_id, expires_at, revoked FROM refresh_session WHERE token_hash = ?",
                        (rs, row) -> new RefreshRow(
                                rs.getObject("account_id", UUID.class),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getBoolean("revoked")),
                        tokenHash)
                .stream()
                .findFirst();
    }

    public void revokeRefresh(String tokenHash) {
        jdbc.update("UPDATE refresh_session SET revoked = TRUE WHERE token_hash = ?", tokenHash);
    }

    private Optional<AccountPrincipal> one(String sql, Object key) {
        return jdbc.query(sql, account(), key).stream().findFirst();
    }

    private static RowMapper<AccountPrincipal> account() {
        return (rs, row) -> new AccountPrincipal(
                rs.getObject("id", UUID.class),
                AccountType.parse(rs.getString("account_type")),
                UserRole.parse(rs.getString("role")),
                rs.getString("phone"),
                rs.getString("email"),
                rs.getString("display_name"),
                rs.getObject("master_id", UUID.class),
                rs.getBoolean("pin_configured"),
                rs.getBoolean("disabled"));
    }

    public record OtpRow(String codeHash, String displayName, String email, Instant expiresAt, int attempts) {}

    public record RefreshRow(UUID accountId, Instant expiresAt, boolean revoked) {}
}
