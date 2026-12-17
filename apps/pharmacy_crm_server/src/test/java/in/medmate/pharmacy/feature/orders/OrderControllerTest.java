package in.medmate.pharmacy.feature.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.orders.AdminOrderService;
import in.medmate.pharmacy.application.orders.AdminOrderService.FileBody;
import in.medmate.pharmacy.application.orders.CheckoutService;
import in.medmate.pharmacy.application.orders.CustomerOrderService;
import in.medmate.pharmacy.application.orders.OfferDispatch;
import in.medmate.pharmacy.application.orders.OrderViews.CheckoutBody;
import in.medmate.pharmacy.application.orders.OrderViews.OrderList;
import in.medmate.pharmacy.application.orders.OrderViews.OrderStats;
import in.medmate.pharmacy.application.orders.PaymentService;
import in.medmate.pharmacy.application.orders.PharmacyOrderService;
import in.medmate.pharmacy.application.orders.PharmacyOrderService.OnlineAccept;
import in.medmate.pharmacy.application.orders.RiderTripService;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class OrderControllerTest {

  private final CheckoutService checkout = mock(CheckoutService.class);
  private final CustomerOrderService customers = mock(CustomerOrderService.class);
  private final PaymentService payments = mock(PaymentService.class);
  private final PharmacyOrderService pharmacy = mock(PharmacyOrderService.class);
  private final RiderTripService riders = mock(RiderTripService.class);
  private final OfferDispatch offers = mock(OfferDispatch.class);
  private final AdminOrderService admin = mock(AdminOrderService.class);
  private final OrderController controller =
      new OrderController(checkout, customers, payments, pharmacy, riders, offers, admin);
  private final UUID orderId = UUID.randomUUID();

  @Test
  void routesDelegate() throws Exception {
    when(checkout.checkout("key", null)).thenReturn(new CheckoutBody(List.of()));
    OrderList empty = OrderList.blank(List.of());
    when(customers.list()).thenReturn(empty);
    when(pharmacy.list()).thenReturn(empty);
    when(pharmacy.onlineAccept()).thenReturn(new OnlineAccept(true));
    when(pharmacy.setOnlineAccept(null)).thenReturn(new OnlineAccept(false));
    when(riders.list()).thenReturn(List.of());
    when(payments.returnTarget("1"))
        .thenReturn("medmate-pharmacycustomer://payment/return?order_id=1");
    when(offers.poll()).thenReturn(new OfferDispatch.OfferBody(null));
    assertThat(controller.checkout("key", null).getBody().success()).isTrue();
    assertThat(controller.customerOrders().getBody().data().orders()).isEmpty();
    assertThat(controller.customerOrders().getBody().data().stats())
        .isEqualTo(new OrderStats(0, 0, "0.00"));
    assertThat(controller.customerOrder(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.cancel(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.confirm(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.reopen(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.tracking(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.pharmacyOrders().getBody().data().stats().spentOnDelivered())
        .isEqualTo("0.00");
    assertThat(controller.onlineAccept().getBody().data().accept()).isTrue();
    assertThat(controller.setOnlineAccept(null).getBody().data().accept()).isFalse();
    assertThat(controller.pharmacyOrder(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .decision(orderId, new ObjectMapper().readTree("{\"decision\":\"accept\"}"))
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(controller.riderOrders().getBody().data()).isEmpty();
    assertThat(controller.riderOrder(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.claim(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.arrived(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.onTheWay(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.arrivedCustomer(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.deliveryOtp(orderId, null).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.riderPayment(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.deliver(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.poll().getBody().data().offer()).isNull();
    assertThat(controller.approve(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.deny(orderId).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(controller.webhook("1", "sig", new byte[] {1}).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(controller.webhook("1", "sig", null).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.returned("1").getStatusCode()).isEqualTo(HttpStatus.FOUND);
    assertThat(
            controller
                .adminOrders(null, null, null, null, null, null, null, null, null, null, null)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(controller.adminOrder(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    when(admin.photo(orderId)).thenReturn(new FileBody(new byte[] {1, 2}, "image/jpeg"));
    assertThat(controller.adminParcel(orderId).getBody()).containsExactly(1, 2);
    assertThat(controller.prescriptionQueue("pending").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.prescription(orderId).getStatusCode()).isEqualTo(HttpStatus.OK);
    when(admin.prescriptionFile(orderId))
        .thenReturn(new FileBody(new byte[] {3}, "application/pdf"));
    assertThat(controller.prescriptionFile(orderId).getHeaders().getContentType().toString())
        .isEqualTo("application/pdf");
    assertThat(controller.prescriptionDecision(orderId, null).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(controller.parcelPhoto(orderId, null).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .parcelPhoto(orderId, new MockMultipartFile("photo", new byte[0]))
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .parcelPhoto(
                    orderId,
                    new MockMultipartFile("photo", "dir/parcel.png", "image/png", new byte[] {9}))
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getBytes()).thenThrow(new IOException("disk"));
    assertThatThrownBy(() -> controller.parcelPhoto(orderId, broken))
        .isInstanceOf(ApiException.class);
    verify(offers).deny(orderId);
    verify(payments).ingest("1", new byte[0], "sig");
  }
}
