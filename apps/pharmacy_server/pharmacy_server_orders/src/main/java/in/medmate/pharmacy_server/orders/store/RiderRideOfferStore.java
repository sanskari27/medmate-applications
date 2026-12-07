package in.medmate.pharmacy_server.orders.store;

import in.medmate.pharmacy_server.orders.RideOfferRules;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile({"local", "prod", "identity-it"})
public class RiderRideOfferStore {

    private static final Logger log = LoggerFactory.getLogger(RiderRideOfferStore.class);

    private final JdbcClient jdbc;

    public RiderRideOfferStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record RideOffer(
            UUID riderId,
            UUID orderId,
            String status,
            int distanceMeters,
            int durationSeconds,
            int tripMeters,
            int tripDurationSeconds,
            int earnRupees,
            Instant expiresAt) {}

    public record OpenPin(UUID orderId, double radiusKm, double latitude, double longitude) {}

    /** Serializes polls for one rider so two requests cannot attach two open offers. */
    public void lockRider(UUID riderId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(:hi, :lo)")
                .param("hi", (int) (riderId.getMostSignificantBits() >> 32))
                .param("lo", (int) riderId.getLeastSignificantBits())
                .query(Object.class)
                .optional();
    }

    public Optional<RideOffer> lockOffered(UUID riderId) {
        return jdbc.sql(
                        """
                        SELECT rider_id, order_id, status, distance_meters, duration_seconds,
                               trip_meters, trip_duration_seconds, earn_rupees, expires_at
                        FROM rider_ride_offers
                        WHERE rider_id = :rider AND status = 'OFFERED'
                        FOR UPDATE
                        """)
                .param("rider", riderId)
                .query(RiderRideOfferStore::offer)
                .optional();
    }

    public Optional<RideOffer> lock(UUID riderId, UUID orderId) {
        return jdbc.sql(
                        """
                        SELECT rider_id, order_id, status, distance_meters, duration_seconds,
                               trip_meters, trip_duration_seconds, earn_rupees, expires_at
                        FROM rider_ride_offers
                        WHERE rider_id = :rider AND order_id = :order
                        FOR UPDATE
                        """)
                .param("rider", riderId)
                .param("order", orderId)
                .query(RiderRideOfferStore::offer)
                .optional();
    }

    public void expire(UUID riderId, UUID orderId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE rider_ride_offers
                        SET status = 'EXPIRED', updated_at = :now
                        WHERE rider_id = :rider AND order_id = :order AND status = 'OFFERED'
                        """)
                .param("now", Timestamp.from(now))
                .param("rider", riderId)
                .param("order", orderId)
                .update();
    }

    public int saveOffered(
            UUID riderId,
            UUID orderId,
            int distanceMeters,
            int durationSeconds,
            int tripMeters,
            int tripDurationSeconds,
            int earnRupees,
            Instant expiresAt,
            Instant now) {
        return jdbc.sql(
                        """
                        INSERT INTO rider_ride_offers (
                          rider_id, order_id, status, distance_meters, duration_seconds,
                          trip_meters, trip_duration_seconds, earn_rupees, expires_at,
                          created_at, updated_at)
                        VALUES (
                          :rider, :order, 'OFFERED', :meters, :seconds,
                          :tripMeters, :tripSeconds, :earn, :expires, :now, :now)
                        ON CONFLICT (rider_id, order_id) DO UPDATE
                        SET status = 'OFFERED',
                            distance_meters = EXCLUDED.distance_meters,
                            duration_seconds = EXCLUDED.duration_seconds,
                            trip_meters = EXCLUDED.trip_meters,
                            trip_duration_seconds = EXCLUDED.trip_duration_seconds,
                            earn_rupees = EXCLUDED.earn_rupees,
                            expires_at = EXCLUDED.expires_at,
                            updated_at = EXCLUDED.updated_at
                        WHERE rider_ride_offers.status IN ('OFFERED', 'EXPIRED')
                           OR (rider_ride_offers.status = 'DENIED'
                               AND rider_ride_offers.updated_at <= :now - (:holdSeconds * INTERVAL '1 second'))
                        """)
                .param("rider", riderId)
                .param("order", orderId)
                .param("meters", distanceMeters)
                .param("seconds", durationSeconds)
                .param("tripMeters", tripMeters)
                .param("tripSeconds", tripDurationSeconds)
                .param("earn", earnRupees)
                .param("expires", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .param("holdSeconds", RideOfferRules.DENIAL_HOLD_SECONDS)
                .update();
    }

    /**
     * Drops rejections older than {@code cutoff} and takes those riders back off the order's
     * already-offered list, so the same ride can be offered again.
     */
    @Transactional
    public int releaseExpiredDenials(Instant cutoff, Instant now) {
        jdbc.sql(
                        """
                        UPDATE order_offers AS offers
                        SET offered_rider_ids = ARRAY(
                              SELECT rider
                              FROM unnest(offers.offered_rider_ids) AS rider
                              WHERE NOT EXISTS (
                                SELECT 1
                                FROM rider_ride_offers denied
                                WHERE denied.order_id = offers.order_id
                                  AND denied.rider_id = rider
                                  AND denied.status = 'DENIED'
                                  AND denied.updated_at <= :cutoff
                              )
                            ),
                            updated_at = :now
                        WHERE EXISTS (
                          SELECT 1
                          FROM rider_ride_offers denied
                          WHERE denied.order_id = offers.order_id
                            AND denied.status = 'DENIED'
                            AND denied.updated_at <= :cutoff
                            AND denied.rider_id = ANY (offers.offered_rider_ids)
                        )
                        """)
                .param("cutoff", Timestamp.from(cutoff))
                .param("now", Timestamp.from(now))
                .update();
        int removed = jdbc.sql(
                        """
                        DELETE FROM rider_ride_offers
                        WHERE status = 'DENIED' AND updated_at <= :cutoff
                        """)
                .param("cutoff", Timestamp.from(cutoff))
                .update();
        if (removed > 0) {
            log.info("Released {} denied ride offers so those riders can be offered again", removed);
        }
        return removed;
    }

    /** True when this call denied the offer, or it was already denied. */
    public boolean deny(UUID riderId, UUID orderId, Instant now) {
        int updated = jdbc.sql(
                        """
                        UPDATE rider_ride_offers
                        SET status = 'DENIED', updated_at = :now
                        WHERE rider_id = :rider AND order_id = :order AND status = 'OFFERED'
                        """)
                .param("now", Timestamp.from(now))
                .param("rider", riderId)
                .param("order", orderId)
                .update();
        if (updated == 1) {
            return true;
        }
        return jdbc.sql(
                        """
                        SELECT status FROM rider_ride_offers
                        WHERE rider_id = :rider AND order_id = :order
                        """)
                .param("rider", riderId)
                .param("order", orderId)
                .query(String.class)
                .optional()
                .filter("DENIED"::equals)
                .isPresent();
    }

    public void approveIfOffered(UUID riderId, UUID orderId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE rider_ride_offers
                        SET status = 'APPROVED', updated_at = :now
                        WHERE rider_id = :rider AND order_id = :order AND status = 'OFFERED'
                        """)
                .param("now", Timestamp.from(now))
                .param("rider", riderId)
                .param("order", orderId)
                .update();
    }

    public Set<UUID> deniedOrders(UUID riderId, Instant deniedAfter) {
        return Set.copyOf(jdbc.sql(
                        """
                        SELECT order_id FROM rider_ride_offers
                        WHERE rider_id = :rider AND status = 'DENIED' AND updated_at > :after
                        """)
                .param("rider", riderId)
                .param("after", Timestamp.from(deniedAfter))
                .query((rs, row) -> rs.getObject("order_id", UUID.class))
                .list());
    }

    public Set<UUID> deniedRiders(UUID orderId, Instant deniedAfter) {
        return Set.copyOf(jdbc.sql(
                        """
                        SELECT rider_id FROM rider_ride_offers
                        WHERE order_id = :order AND status = 'DENIED' AND updated_at > :after
                        """)
                .param("order", orderId)
                .param("after", Timestamp.from(deniedAfter))
                .query((rs, row) -> rs.getObject("rider_id", UUID.class))
                .list());
    }

    public List<OpenPin> openPins() {
        return jdbc.sql(
                        """
                        SELECT o.id AS order_id, offers.radius_km, p.latitude, p.longitude
                        FROM order_offers offers
                        JOIN customer_order o ON o.id = offers.order_id
                        JOIN customer_order_pharmacy link ON link.order_id = o.id
                        JOIN pharmacy p ON p.id = link.pharmacy_id
                        WHERE offers.closed_at IS NULL
                          AND o.status = 'ASSIGNING_RIDER'
                          AND o.rider_account_id IS NULL
                          AND p.latitude IS NOT NULL
                          AND p.longitude IS NOT NULL
                        LIMIT 200
                        """)
                .query(RiderRideOfferStore::pin)
                .list();
    }

    private static RideOffer offer(ResultSet rs, int row) throws SQLException {
        return new RideOffer(
                rs.getObject("rider_id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getString("status"),
                rs.getInt("distance_meters"),
                rs.getInt("duration_seconds"),
                rs.getInt("trip_meters"),
                rs.getInt("trip_duration_seconds"),
                rs.getInt("earn_rupees"),
                rs.getTimestamp("expires_at").toInstant());
    }

    private static OpenPin pin(ResultSet rs, int row) throws SQLException {
        return new OpenPin(
                rs.getObject("order_id", UUID.class),
                rs.getDouble("radius_km"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"));
    }
}
