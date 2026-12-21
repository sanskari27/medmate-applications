package in.medmate.pharmacy.application.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class OffsetPagesTest {

  @Test
  void walksAnOffsetWindow() {
    Sort sort = Sort.by("productName");
    OffsetPages first = new OffsetPages(0, 5, sort);
    assertThat(first.getPageNumber()).isZero();
    assertThat(first.getPageSize()).isEqualTo(5);
    assertThat(first.getOffset()).isZero();
    assertThat(first.getSort()).isEqualTo(sort);
    assertThat(first.hasPrevious()).isFalse();
    assertThat(first.previousOrFirst().getOffset()).isZero();
    assertThat(first.next().getOffset()).isEqualTo(5);
    assertThat(first.withPage(2).getOffset()).isEqualTo(10);
    assertThat(first.first().getOffset()).isZero();

    OffsetPages mid = new OffsetPages(5, 5, sort);
    assertThat(mid.hasPrevious()).isTrue();
    assertThat(mid.previousOrFirst().getOffset()).isZero();

    OffsetPages far = new OffsetPages(12, 5, sort);
    assertThat(far.getPageNumber()).isEqualTo(2);
    assertThat(far.previousOrFirst().getOffset()).isEqualTo(7);

    OffsetPages zero = new OffsetPages(0, 0, sort);
    assertThat(zero.getPageNumber()).isZero();
  }
}
