package in.medmate.pharmacy_server.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RiderPayTest {

    @Test
    void payIsThePerOrderRatePlusThePerKilometreRateForTheTrip() {
        assertThat(RiderPay.earnRupees(20, 4, 3700)).isEqualTo(35);
        assertThat(RiderPay.earnRupees(null, null, 1000)).isZero();
        assertThat(RiderPay.earnRupees(10, null, 5000)).isEqualTo(10);
        assertThat(RiderPay.earnRupees(null, 5, 1500)).isEqualTo(8);
    }

    @Test
    void theDropAreaPrefersTheSecondAddressLine() {
        assertThat(RiderPay.dropArea(" HSR Sector 4 ", "Bengaluru")).isEqualTo("HSR Sector 4");
        assertThat(RiderPay.dropArea("  ", " Bengaluru ")).isEqualTo("Bengaluru");
        assertThat(RiderPay.dropArea(null, null)).isEmpty();
    }

    @Test
    void aPushCarriesTheLockedPayAndBothDistances() {
        assertThat(RiderPay.pushData(2200, 480, 35, 3700))
                .containsEntry("distanceMeters", "2200")
                .containsEntry("durationSeconds", "480")
                .containsEntry("earnRupees", "35")
                .containsEntry("tripMeters", "3700");
    }

    @Test
    void aMissingRoadMatrixFallsBackToTheStraightLine() {
        TripMeasure.Trip trip = TripMeasure.between(null, 12.97, 77.59, 12.97, 77.59);
        assertThat(trip.meters()).isZero();
        assertThat(trip.seconds()).isEqualTo(OrderRules.deliveryMinutes(0) * 60);

        TripMeasure.Trip driven = TripMeasure.between(
                (origins, destination) ->
                        Optional.of(List.of(new in.medmate.pharmacy_server.orders.maps.RoadMatrix.Leg(0, 3700, 900))),
                12.97,
                77.59,
                12.91,
                77.64);
        assertThat(driven).isEqualTo(new TripMeasure.Trip(3700, 900));

        TripMeasure.Trip straight =
                TripMeasure.between((origins, destination) -> Optional.empty(), 12.9716, 77.5946, 12.9352, 77.6245);
        TripMeasure.Trip none = TripMeasure.between(
                (origins, destination) -> Optional.of(List.of()), 12.9716, 77.5946, 12.9352, 77.6245);
        assertThat(none.meters()).isEqualTo(straight.meters());
        assertThat(straight.meters()).isPositive();
        assertThat(straight.seconds()).isPositive();

        TripMeasure.Trip absent =
                TripMeasure.between((origins, destination) -> null, 12.9716, 77.5946, 12.9352, 77.6245);
        assertThat(absent.meters()).isEqualTo(straight.meters());
    }
}
