package in.medmate.pharmacy_server.notifications.store;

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
public class PushTokenStore {

    private final JdbcClient jdbc;

    public PushTokenStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void save(UUID accountId, String audience, String platform, String token, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO device_push_token (id, account_id, audience, platform, token, updated_at)
                        VALUES (:id, :account, :audience, :platform, :token, :now)
                        ON CONFLICT (token) DO UPDATE SET
                          account_id = EXCLUDED.account_id,
                          audience = EXCLUDED.audience,
                          platform = EXCLUDED.platform,
                          updated_at = EXCLUDED.updated_at
                        """)
                .param("id", UUID.randomUUID())
                .param("account", accountId)
                .param("audience", audience)
                .param("platform", platform)
                .param("token", token)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void delete(UUID accountId, String audience, String token) {
        jdbc.sql(
                        """
                        DELETE FROM device_push_token
                        WHERE token = :token AND account_id = :account AND audience = :audience
                        """)
                .param("token", token)
                .param("account", accountId)
                .param("audience", audience)
                .update();
    }

    public void deleteToken(String token) {
        jdbc.sql("DELETE FROM device_push_token WHERE token = :token")
                .param("token", token)
                .update();
    }

    public List<String> tokens(UUID accountId, String audience) {
        return jdbc.sql(
                        """
                        SELECT token FROM device_push_token
                        WHERE account_id = :account AND audience = :audience
                        """)
                .param("account", accountId)
                .param("audience", audience)
                .query(PushTokenStore::token)
                .list();
    }

    public boolean customerNotifications(UUID accountId) {
        Optional<Boolean> enabled = jdbc.sql(
                        """
                        SELECT notifications FROM customer_privacy WHERE account_id = :account
                        """)
                .param("account", accountId)
                .query(PushTokenStore::flag)
                .optional();
        return enabled.orElse(false);
    }

    public List<UUID> onlineRiderIds() {
        return jdbc.sql(
                        """
                        SELECT account_id FROM rider_profile
                        WHERE online = TRUE AND verification_status = 'approved'
                        """)
                .query(PushTokenStore::account)
                .list();
    }

    private static String token(ResultSet rs, int row) throws SQLException {
        return rs.getString("token");
    }

    private static Boolean flag(ResultSet rs, int row) throws SQLException {
        return rs.getBoolean("notifications");
    }

    private static UUID account(ResultSet rs, int row) throws SQLException {
        return rs.getObject("account_id", UUID.class);
    }
}
