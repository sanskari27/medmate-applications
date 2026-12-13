package in.medmate.pharmacy.application.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Denied;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import in.medmate.pharmacy.domain.riders.RiderRules.Limited;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RiderSupportTest {

  @Test
  void mapsRuleFailuresAndOrdersAreNotStarted() {
    assertThat(new RiderHttp()).isNotNull();
    assertThat(new NoOrders().count(UUID.randomUUID())).isZero();
    assertThatThrownBy(
            () ->
                RiderHttp.get(
                    () -> {
                      throw new Invalid("bad");
                    }))
        .isInstanceOf(ApiException.class)
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    assertThatThrownBy(
            () ->
                RiderHttp.get(
                    () -> {
                      throw new Conflict("busy");
                    }))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(
            () ->
                RiderHttp.get(
                    () -> {
                      throw new Denied("no");
                    }))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    assertThatThrownBy(
            () ->
                RiderHttp.get(
                    () -> {
                      throw new Limited("soon");
                    }))
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus())
                    .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    assertThat(RiderHttp.get(() -> "ok")).isEqualTo("ok");
  }
}
