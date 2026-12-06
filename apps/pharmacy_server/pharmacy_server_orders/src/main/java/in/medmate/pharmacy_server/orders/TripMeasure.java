package in.medmate.pharmacy_server.orders;

import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import java.util.List;
import java.util.Optional;

/** Driving leg from the first pharmacy to the drop. Haversine when the road matrix is missing. */
public final class TripMeasure {

    private TripMeasure() {}

    public record Trip(int meters, int seconds) {}

    public static Trip between(RoadMatrix roads, double fromLat, double fromLng, double toLat, double toLng) {
        if (roads != null) {
            Optional<List<RoadMatrix.Leg>> matrix =
                    roads.driving(List.of(new RoadMatrix.Pin(fromLat, fromLng)), new RoadMatrix.Pin(toLat, toLng));
            if (matrix != null && matrix.isPresent() && !matrix.get().isEmpty()) {
                RoadMatrix.Leg leg = matrix.get().get(0);
                return new Trip(leg.distanceMeters(), leg.durationSeconds());
            }
        }
        double km = RiderLocationRules.haversineKm(fromLat, fromLng, toLat, toLng);
        return new Trip((int) Math.round(km * 1000), OrderRules.deliveryMinutes(km) * 60);
    }
}
