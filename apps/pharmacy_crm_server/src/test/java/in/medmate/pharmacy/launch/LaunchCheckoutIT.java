package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LaunchCheckoutIT extends LaunchIT {

  @Test
  void aDoubleTapPlacesOneOrderAndBothTapsSeeIt() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login customer = shopper(shop, stock(shop, 10), 1);
    List<Reply> replies = together(4, () -> checkout(customer, "double-tap"));
    assertThat(count(replies, 200)).isEqualTo(4);
    Set<String> ids = new HashSet<>();
    for (Reply reply : replies) {
      ids.add(reply.body().path("data").path("orders").path(0).path("id").asText());
    }
    assertThat(ids).hasSize(1);
    assertThat(number("select count(*) from customer_order where account_id = ?", customer.id()))
        .isEqualTo(1);
  }

  @Test
  void theLastPackIsSoldOnlyOnce() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String product = stock(shop, 1);
    List<Login> customers = List.of(shopper(shop, product, 1), shopper(shop, product, 1));
    AtomicInteger next = new AtomicInteger();
    List<Reply> replies =
        together(2, () -> checkout(customers.get(next.getAndIncrement()), "last-pack"));
    assertThat(count(replies, 200)).isEqualTo(1);
    assertThat(count(replies, 400)).isEqualTo(1);
  }
}
