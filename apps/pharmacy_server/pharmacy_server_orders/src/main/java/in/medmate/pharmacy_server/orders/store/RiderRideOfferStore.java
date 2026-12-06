package in.medmate.pharmacy_server.orders.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile({"local", "prod", "identity-it"})
public class RiderRideOfferStore {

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
                .update();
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

    public Set<UUID> deniedOrders(UUID riderId) {
        return Set.copyOf(jdbc.sql(
                        """
                        SELECT order_id FROM rider_ride_offers
                        WHERE rider_id = :rider AND status = 'DENIED'
                        """)
                .param("rider", riderId)
                .query((rs, row) -> rs.getObject("order_id", UUID.class))
                .list());
    }

    public Set<UUID> deniedRiders(UUID orderId) {
        return Set.copyOf(jdbc.sql(
                        """
                        SELECT rider_id FROM rider_ride_offers
                        WHERE order_id = :order AND status = 'DENIED'
                        """)
                .param("order", orderId)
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
