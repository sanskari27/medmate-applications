package in.medmate.pharmacy.application.approvals;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReasonsTest {

  @Test
  void constructs() {
    assertThat(new Reasons()).isNotNull();
  }
}
