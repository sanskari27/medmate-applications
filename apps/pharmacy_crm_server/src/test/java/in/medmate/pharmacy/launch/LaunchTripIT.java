package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.riders.RiderIdleSweep;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LaunchTripIT extends LaunchIT {

  @Autowired private RiderIdleSweep sweep;

  @Test
  void aWrongDeliveryCodeIsAnsweredAndCounted() throws Exception {
    Login rider = rider();
    UUID order = order(login("customer").id(), rider.id(), "RIDER_ARRIVED_CUSTOMER", "100");
    Reply wrong =
        call(
            "POST",
            "/api/v1/rider/orders/" + order + "/delivery-otp",
            Map.of("otp", "0000"),
            rider.token());
    assertThat(wrong.status()).isEqualTo(400);
    assertThat(
            jdbc.queryForObject(
                "select delivery_otp_attempts from customer_order where id = ?",
                Integer.class,
                order))
        .isEqualTo(1);
    Reply right =
        call(
            "POST",
            "/api/v1/rider/orders/" + order + "/delivery-otp",
            Map.of("otp", "1234"),
            rider.token());
    assertThat(right.status()).isEqualTo(200);
  }

  @Test
  void aRiderWhoLosesSignalDuringATripCanContinue() throws Exception {
    Login rider = rider();
    order(login("customer").id(), rider.id(), "RIDER_ON_THE_WAY", "100");
    jdbc.update("insert into rider_duty (account_id, busy) values (?, true)", rider.id());
    jdbc.update(
        "insert into rider_location (account_id, latitude, longitude, recorded_at)"
            + " values (?, 12.97, 77.59, now() - interval '10 minutes')",
        rider.id());
    sweep.sweep();
    assertThat(online(rider.id())).isTrue();

    jdbc.update("update rider_profile set online = false where account_id = ?", rider.id());
    assertThat(
            call(
                    "POST",
                    "/api/v1/rider/location",
                    Map.of("latitude", 12.98, "longitude", 77.6),
                    rider.token())
                .status())
        .isEqualTo(200);
    assertThat(
            call("POST", "/api/v1/rider/presence", Map.of("online", true), rider.token()).status())
        .isEqualTo(200);
    assertThat(online(rider.id())).isTrue();
  }

  private boolean online(UUID riderId) {
    return jdbc.queryForObject(
        "select online from rider_profile where account_id = ?", Boolean.class, riderId);
  }
}
