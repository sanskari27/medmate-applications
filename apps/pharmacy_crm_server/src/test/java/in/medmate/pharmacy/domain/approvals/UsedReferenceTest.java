package in.medmate.pharmacy.domain.approvals;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UsedReferenceTest {

  @Test
  void hibernateCanMakeOne() {
    // The server inserts and locks these rows with SQL and never loads one.
    assertThat(new UsedReference()).isNotNull();
  }
}
