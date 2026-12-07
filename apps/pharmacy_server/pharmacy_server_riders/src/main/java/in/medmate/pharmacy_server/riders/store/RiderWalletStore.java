package in.medmate.pharmacy_server.riders.store;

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
public class RiderWalletStore {

    private final JdbcClient jdbc;

    public RiderWalletStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record WalletRow(UUID riderId, int balance, Instant createdAt) {}

    public record EntryRow(UUID id, int amount, String kind, UUID orderId, UUID cashoutId, Instant createdAt) {}

    public void ensure(UUID riderId, Instant createdAt) {
        jdbc.sql(
                        """
                        INSERT INTO rider_wallet (rider_id, balance, created_at)
                        VALUES (:id, 0, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", riderId)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    public Optional<WalletRow> find(UUID riderId) {
        return jdbc.sql("SELECT rider_id, balance, created_at FROM rider_wallet WHERE rider_id = :id")
                .param("id", riderId)
                .query(RiderWalletStore::wallet)
                .optional();
    }

    public int lock(UUID riderId) {
        return jdbc.sql("SELECT balance FROM rider_wallet WHERE rider_id = :id FOR UPDATE")
                .param("id", riderId)
                .query(Integer.class)
                .single();
    }

    public List<EntryRow> list(UUID riderId) {
        return jdbc.sql(
                        """
                        SELECT id, amount, kind, order_id, cashout_id, created_at
                        FROM rider_wallet_entry
                        WHERE rider_id = :rider
                        ORDER BY created_at DESC, id DESC
                        """)
                .param("rider", riderId)
                .query(RiderWalletStore::entry)
                .list();
    }

    public boolean insertEarn(UUID id, UUID riderId, int amount, UUID orderId, Instant createdAt) {
        int updated = jdbc.sql(
                        """
                        INSERT INTO rider_wallet_entry (
                          id, rider_id, amount, kind, order_id, cashout_id, created_at)
                        VALUES (:id, :rider, :amount, 'earn', :orderId, NULL, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", id)
                .param("rider", riderId)
                .param("amount", amount)
                .param("orderId", orderId, Types.OTHER)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
        return updated == 1;
    }

    public void insertCashout(
            UUID id,
            UUID riderId,
            int amount,
            String payoutKind,
            String accountHolder,
            String accountNumber,
            String ifsc,
            String upiId,
            Instant createdAt) {
        jdbc.sql(
                        """
                        INSERT INTO rider_cashout (
                          id, rider_id, amount, status, payout_kind, account_holder,
                          account_number, ifsc, upi_id, created_at)
                        VALUES (
                          :id, :rider, :amount, 'requested', :kind, :holder,
                          :accountNumber, :ifsc, :upi, :createdAt)
                        """)
                .param("id", id)
                .param("rider", riderId)
                .param("amount", amount)
                .param("kind", payoutKind)
                .param("holder", accountHolder, Types.VARCHAR)
                .param("accountNumber", accountNumber, Types.VARCHAR)
                .param("ifsc", ifsc, Types.VARCHAR)
                .param("upi", upiId, Types.VARCHAR)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    public void insertCashoutEntry(UUID id, UUID riderId, int amount, UUID cashoutId, Instant createdAt) {
        jdbc.sql(
                        """
                        INSERT INTO rider_wallet_entry (
                          id, rider_id, amount, kind, order_id, cashout_id, created_at)
                        VALUES (:id, :rider, :amount, 'cashout', NULL, :cashoutId, :createdAt)
                        """)
                .param("id", id)
                .param("rider", riderId)
                .param("amount", amount)
                .param("cashoutId", cashoutId)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    public void addBalance(UUID riderId, int delta) {
        int updated = jdbc.sql(
                        """
                        UPDATE rider_wallet
                        SET balance = balance + :delta
                        WHERE rider_id = :id AND balance + :delta >= 0
                        """)
                .param("id", riderId)
                .param("delta", delta)
                .update();
        if (updated != 1) {
            throw new IllegalStateException("Wallet balance was not updated");
        }
    }

    private static WalletRow wallet(ResultSet rs, int ignored) throws SQLException {
        return new WalletRow(
                rs.getObject("rider_id", UUID.class),
                rs.getInt("balance"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static EntryRow entry(ResultSet rs, int ignored) throws SQLException {
        return new EntryRow(
                rs.getObject("id", UUID.class),
                rs.getInt("amount"),
                rs.getString("kind"),
                rs.getObject("order_id", UUID.class),
                rs.getObject("cashout_id", UUID.class),
                rs.getTimestamp("created_at").toInstant());
    }
}
