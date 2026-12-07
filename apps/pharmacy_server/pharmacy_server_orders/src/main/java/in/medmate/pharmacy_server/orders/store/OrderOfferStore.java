package in.medmate.pharmacy_server.orders.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class OrderOfferStore {

    private final JdbcClient jdbc;

    public OrderOfferStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Offer(
            UUID orderId,
            int wave,
            String nextAction,
            double radiusKm,
            List<UUID> offeredRiderIds,
            Instant nextWaveAt,
            Instant createdAt) {}

    public void insertOpen(UUID orderId, double radiusKm, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO order_offers (
                          order_id, wave, next_action, radius_km, next_wave_at, created_at, updated_at)
                        VALUES (:id, 0, 'NEAR', :radius, :now, :now, :now)
                        """)
                .param("id", orderId)
                .param("radius", radiusKm)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void insertNoPin(UUID orderId, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO order_offers (
                          order_id, wave, next_action, radius_km, closed_at, closed_reason, created_at, updated_at)
                        VALUES (:id, 0, NULL, 0, :now, 'NO_PIN', :now, :now)
                        """)
                .param("id", orderId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * Opens the search again for orders still waiting on a rider. A finished search, and an
     * assigning order that never got an offer row, both start another wide pass immediately.
     */
    public int resumeAssigning(double radiusKm, Instant now) {
        Timestamp stamp = Timestamp.from(now);
        int reopened = jdbc.sql(
                        """
                        UPDATE order_offers AS offers
                        SET closed_at = NULL,
                            closed_reason = NULL,
                            next_action = 'WIDE_RETRY',
                            next_wave_at = :now,
                            updated_at = :now
                        FROM customer_order o
                        WHERE offers.order_id = o.id
                          AND offers.closed_reason = 'EXHAUSTED'
                          AND o.status = 'ASSIGNING_RIDER'
                          AND o.rider_account_id IS NULL
                        """)
                .param("now", stamp)
                .update();
        int inserted = jdbc.sql(
                        """
                        INSERT INTO order_offers (
                          order_id, wave, next_action, radius_km, next_wave_at, created_at, updated_at)
                        SELECT o.id, 3, 'WIDE_RETRY', :radius, :now, :now, :now
                        FROM customer_order o
                        WHERE o.status = 'ASSIGNING_RIDER'
                          AND o.rider_account_id IS NULL
                          AND EXISTS (
                            SELECT 1
                            FROM customer_order_pharmacy link
                            JOIN pharmacy p ON p.id = link.pharmacy_id
                            WHERE link.order_id = o.id
                              AND p.latitude IS NOT NULL
                              AND p.longitude IS NOT NULL)
                          AND NOT EXISTS (SELECT 1 FROM order_offers existing WHERE existing.order_id = o.id)
                        """)
                .param("radius", radiusKm)
                .param("now", stamp)
                .update();
        return reopened + inserted;
    }

    public List<UUID> due(Instant now) {
        return jdbc.sql(
                        """
                        SELECT order_id FROM order_offers
                        WHERE closed_at IS NULL AND next_wave_at <= :now
                        ORDER BY next_wave_at
                        LIMIT 50
                        """)
                .param("now", Timestamp.from(now))
                .query((rs, row) -> rs.getObject("order_id", UUID.class))
                .list();
    }

    /** Locks one due row and pushes its next check forward so a second worker skips it. */
    public Optional<Offer> lease(UUID orderId, Instant now, Instant until) {
        List<Offer> rows = jdbc.sql(
                        """
                        SELECT order_id, wave, next_action, radius_km,
                               array_to_string(offered_rider_ids, ',') AS offered,
                               next_wave_at, created_at
                        FROM order_offers
                        WHERE order_id = :id AND closed_at IS NULL AND next_wave_at <= :now
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("id", orderId)
                .param("now", Timestamp.from(now))
                .query(OrderOfferStore::offer)
                .list();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        jdbc.sql(
                        """
                        UPDATE order_offers SET next_wave_at = :until, updated_at = :now WHERE order_id = :id
                        """)
                .param("until", Timestamp.from(until))
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
        return Optional.of(rows.get(0));
    }

    public boolean apply(
            UUID orderId,
            String expectedAction,
            int wave,
            double radiusKm,
            String nextAction,
            Instant nextAt,
            List<UUID> offered,
            Instant now) {
        String ids = join(offered);
        return jdbc.sql(
                                """
                        UPDATE order_offers
                        SET wave = :wave,
                            radius_km = :radius,
                            next_action = :next,
                            next_wave_at = :at,
                            offered_rider_ids = offered_rider_ids || CASE
                              WHEN :ids = '' THEN '{}'::uuid[]
                              ELSE CAST(string_to_array(:ids, ',') AS uuid[]) END,
                            updated_at = :now
                        WHERE order_id = :id AND closed_at IS NULL AND next_action = :expected
                        """)
                        .param("wave", wave)
                        .param("radius", radiusKm)
                        .param("next", nextAction)
                        .param("at", Timestamp.from(nextAt))
                        .param("ids", ids)
                        .param("now", Timestamp.from(now))
                        .param("id", orderId)
                        .param("expected", expectedAction)
                        .update()
                == 1;
    }

    /** Closes a give-up and returns the customer id when this call won the update. */
    public Optional<UUID> closeExhausted(UUID orderId, String note, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE order_offers
                        SET closed_at = :now, closed_reason = 'EXHAUSTED', next_action = NULL,
                            next_wave_at = NULL, updated_at = :now
                        WHERE order_id = :id AND closed_at IS NULL
                        """)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
        if (updated != 1) {
            return Optional.empty();
        }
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
        return customer(orderId);
    }

    public void claim(UUID orderId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE order_offers
                        SET closed_at = :now, closed_reason = 'CLAIMED', next_action = NULL,
                            next_wave_at = NULL, updated_at = :now
                        WHERE order_id = :id
                        """)
                .param("now", Timestamp.from(now))
                .param("id", orderId)
                .update();
    }

    public Optional<Offer> find(UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT order_id, wave, next_action, radius_km,
                               array_to_string(offered_rider_ids, ',') AS offered,
                               next_wave_at, created_at
                        FROM order_offers WHERE order_id = :id
                        """)
                .param("id", orderId)
                .query(OrderOfferStore::offer)
                .optional();
    }

    private Optional<UUID> customer(UUID orderId) {
        return jdbc.sql("SELECT account_id FROM customer_order WHERE id = :id")
                .param("id", orderId)
                .query((rs, row) -> rs.getObject("account_id", UUID.class))
                .optional();
    }

    private static String join(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return "";
        }
        return ids.stream()
                .map(UUID::toString)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private static Offer offer(ResultSet rs, int row) throws SQLException {
        Timestamp next = rs.getTimestamp("next_wave_at");
        return new Offer(
                rs.getObject("order_id", UUID.class),
                rs.getInt("wave"),
                rs.getString("next_action"),
                rs.getDouble("radius_km"),
                ids(rs.getString("offered")),
                next == null ? null : next.toInstant(),
                rs.getTimestamp("created_at").toInstant());
    }

    private static List<UUID> ids(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<UUID> values = new ArrayList<>();
        for (String part : csv.split(",")) {
            if (!part.isBlank()) {
                values.add(UUID.fromString(part.trim()));
            }
        }
        return List.copyOf(values);
    }
}
