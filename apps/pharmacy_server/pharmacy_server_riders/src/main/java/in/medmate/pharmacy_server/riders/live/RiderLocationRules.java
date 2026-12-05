package in.medmate.pharmacy_server.riders.live;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** Pure checks for a location ping and a nearby search. No database and no network. */
public final class RiderLocationRules {

    public static final int NEXT_PING_SECONDS = 10;
    public static final int STALE_SECONDS = 30;
    public static final int IDLE_SECONDS = 180;
    public static final int MIN_GAP_SECONDS = 2;

    private static final double EARTH_KM = 6371.0;
    private static final double KM_PER_DEGREE = 111.0;

    private RiderLocationRules() {}

    public static String problem(Double latitude, Double longitude, Double accuracy, Double speed, Double heading) {
        if (latitude == null || longitude == null) {
            return "Latitude and longitude are required";
        }
        if (!coordinate(latitude, -90, 90) || !coordinate(longitude, -180, 180)) {
            return "Latitude or longitude is not valid";
        }
        if (accuracy != null && !coordinate(accuracy, 0, 1000)) {
            return "Accuracy is not valid";
        }
        if (speed != null && !coordinate(speed, 0, 60)) {
            return "Speed is not valid";
        }
        if (heading != null && !coordinate(heading, 0, 360)) {
            return "Heading is not valid";
        }
        return null;
    }

    public static boolean tooSoon(Instant previous, Instant now) {
        if (previous == null || now == null) {
            return false;
        }
        return Duration.between(previous, now).compareTo(Duration.ofSeconds(MIN_GAP_SECONDS)) < 0;
    }

    /** A fix no older than {@link #STALE_SECONDS} can be offered and shown on the map. */
    public static boolean fresh(Instant recordedAt, Instant now) {
        return recordedAt != null && now != null && !recordedAt.isBefore(now.minusSeconds(STALE_SECONDS));
    }

    /** Missing, or older than {@link #IDLE_SECONDS}. Those riders are marked offline. */
    public static boolean idle(Instant recordedAt, Instant now) {
        return recordedAt == null || now == null || recordedAt.isBefore(now.minusSeconds(IDLE_SECONDS));
    }

    public static double haversineKm(double latitude, double longitude, double otherLatitude, double otherLongitude) {
        double lat1 = Math.toRadians(latitude);
        double lat2 = Math.toRadians(otherLatitude);
        double dLat = lat2 - lat1;
        double dLng = Math.toRadians(otherLongitude - longitude);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_KM * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(Math.max(0, 1 - h)));
    }

    public static boolean inBox(
            double latitude, double longitude, double centerLatitude, double centerLongitude, double radiusKm) {
        double latDelta = radiusKm / KM_PER_DEGREE;
        double cosine = Math.cos(Math.toRadians(centerLatitude));
        double lngDelta = radiusKm / (KM_PER_DEGREE * Math.max(0.01, Math.abs(cosine)));
        return Math.abs(latitude - centerLatitude) <= latDelta && Math.abs(longitude - centerLongitude) <= lngDelta;
    }

    public static List<RiderFix> nearby(
            Collection<RiderFix> fixes, double latitude, double longitude, double radiusKm, Instant now) {
        List<RiderFix> matches = new ArrayList<>();
        for (RiderFix fix : fixes) {
            if (fix == null || !fresh(fix.recordedAt(), now)) {
                continue;
            }
            if (!inBox(fix.latitude(), fix.longitude(), latitude, longitude, radiusKm)) {
                continue;
            }
            if (haversineKm(latitude, longitude, fix.latitude(), fix.longitude()) <= radiusKm) {
                matches.add(fix);
            }
        }
        matches.sort(
                Comparator.comparingDouble(fix -> haversineKm(latitude, longitude, fix.latitude(), fix.longitude())));
        return List.copyOf(matches);
    }

    private static boolean coordinate(double value, double min, double max) {
        return Double.isFinite(value) && value >= min && value <= max;
    }
}
