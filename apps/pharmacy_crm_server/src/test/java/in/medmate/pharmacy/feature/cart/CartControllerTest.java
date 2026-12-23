package in.medmate.pharmacy.feature.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartQuote.Prescription;
import in.medmate.pharmacy.application.cart.CartQuote.Totals;
import in.medmate.pharmacy.application.cart.CartService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CartControllerTest {

  private final CartService carts = mock(CartService.class);
  private final CartController controller = new CartController(carts);

  @Test
  void routesDelegate() throws Exception {
    var body = new ObjectMapper().readTree("{}");
    Cart cart =
        new Cart(
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            new Prescription(false, List.of()),
            new Totals(
                "INR", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00"),
            List.of(),
            List.of(),
            "recommended",
            null,
            false,
            List.of(),
            null,
            null,
            null,
            null);
    when(carts.get()).thenReturn(cart);
    when(carts.saveLine(body)).thenReturn(cart);
    when(carts.deleteLine("CART1")).thenReturn(cart);
    when(carts.savePharmacies(body)).thenReturn(cart);
    when(carts.saveCoupon(body)).thenReturn(cart);
    when(carts.deleteCoupon()).thenReturn(cart);
    when(carts.savePayment(body)).thenReturn(cart);
    when(carts.saveDelivery(body)).thenReturn(cart);
    when(carts.savePrescription(body)).thenReturn(cart);

    assertThat(controller.get().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.get().getBody().data()).isSameAs(cart);
    assertThat(controller.saveLine(body).getBody().data()).isSameAs(cart);
    assertThat(controller.deleteLine("CART1").getBody().data()).isSameAs(cart);
    assertThat(controller.savePharmacies(body).getBody().data()).isSameAs(cart);
    assertThat(controller.saveCoupon(body).getBody().data()).isSameAs(cart);
    assertThat(controller.deleteCoupon().getBody().data()).isSameAs(cart);
    assertThat(controller.savePayment(body).getBody().data()).isSameAs(cart);
    assertThat(controller.saveDelivery(body).getBody().data()).isSameAs(cart);
    assertThat(controller.savePrescription(body).getBody().data()).isSameAs(cart);
  }
}
