package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class EmailAddressesTest {

  @Test
  void onlyOneCleanAddressIsAnAddress() {
    new EmailAddresses();
    assertThat(EmailAddresses.clean(" asha.rao+x@shop.co.in ")).isEqualTo("asha.rao+x@shop.co.in");
    for (String wrong :
        List.of(
            "",
            "asha",
            "asha@shop",
            "a@b.co,c@d.co",
            "Asha <a@b.co>",
            "a@b.co\r\nBcc: c@d.co",
            "a b@c.co",
            ".a@b.co",
            "a..b@c.co",
            "a\"b@c.co",
            "x".repeat(65) + "@b.co",
            "a@" + "x".repeat(260) + ".co")) {
      assertThat(EmailAddresses.clean(wrong)).as(wrong).isNull();
    }
    assertThat(EmailAddresses.clean(null)).isNull();
  }
}
