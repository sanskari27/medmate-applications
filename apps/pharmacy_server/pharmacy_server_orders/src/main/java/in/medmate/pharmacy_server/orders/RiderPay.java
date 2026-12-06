package in.medmate.pharmacy_server.orders;

import java.util.Map;

/** Rider earning locked when an offer is made. A missing rate counts as zero. */
public final class RiderPay {

    private RiderPay() {}

    public static int earnRupees(Integer perOrderRupees, Integer perKmRupees, int tripMeters) {
        int perOrder = perOrderRupees == null ? 0 : perOrderRupees;
        int perKm = perKmRupees == null ? 0 : perKmRupees;
        long total = perOrder + Math.round(perKm * (tripMeters / 1000.0));
        if (total < 0) return 0;
        if (total > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) total;
    }

    public static String dropArea(String line2, String city) {
        if (line2 != null && !line2.isBlank()) return line2.trim();
        if (city != null && !city.isBlank()) return city.trim();
        return "";
    }

    public static Map<String, String> pushData(
            int pickupMeters, int pickupSeconds, int earnRupees, int tripMeters) {
        return Map.of(
                "distanceMeters", Integer.toString(pickupMeters),
                "durationSeconds", Integer.toString(pickupSeconds),
                "earnRupees", Integer.toString(earnRupees),
                "tripMeters", Integer.toString(tripMeters));
    }
}
