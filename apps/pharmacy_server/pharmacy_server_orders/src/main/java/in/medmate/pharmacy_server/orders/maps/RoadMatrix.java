package in.medmate.pharmacy_server.orders.maps;

import java.util.List;
import java.util.Optional;

/** Driving distance and duration. Empty means the caller should use haversine. */
public interface RoadMatrix {

    record Pin(double latitude, double longitude) {}

    record Leg(int originIndex, int distanceMeters, int durationSeconds) {}

    Optional<List<Leg>> driving(List<Pin> origins, Pin destination);
}
