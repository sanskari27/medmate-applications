package in.medmate.pharmacy.domain.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderParcelPhotoTest {

  @Test
  void opensAndReplacesTheStoredPhoto() {
    UUID orderId = UUID.randomUUID();
    Instant first = Instant.parse("2026-01-01T00:00:00Z");
    Instant second = Instant.parse("2026-01-02T00:00:00Z");
    OrderParcelPhoto photo =
        OrderParcelPhoto.open(orderId, "image/jpeg", "parcel.jpg", new byte[] {1}, first);
    assertThat(photo.getOrderId()).isEqualTo(orderId);
    assertThat(photo.getContentType()).isEqualTo("image/jpeg");
    assertThat(photo.getFileName()).isEqualTo("parcel.jpg");
    assertThat(photo.getBody()).containsExactly(1);
    photo.replace("image/png", "next.png", new byte[] {2, 3}, second);
    assertThat(photo.getContentType()).isEqualTo("image/png");
    assertThat(photo.getFileName()).isEqualTo("next.png");
    assertThat(photo.getBody()).containsExactly(2, 3);
    CustomerOrder bare = new CustomerOrder();
    assertThat(bare.getTaxTotal()).isEqualByComparingTo("0.00");
    assertThat(bare.getHandlingFee()).isEqualByComparingTo("0.00");
    assertThat(bare.getCodFee()).isEqualByComparingTo("0.00");
    assertThat(bare.getInstantFee()).isEqualByComparingTo("0.00");
    bare.setFeeParts(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
    assertThat(bare.getTaxTotal()).isEqualByComparingTo("1.00");
    assertThat(bare.getHandlingFee()).isEqualByComparingTo("1.00");
    assertThat(bare.getCodFee()).isEqualByComparingTo("1.00");
    assertThat(bare.getInstantFee()).isEqualByComparingTo("1.00");
  }
}
