package in.medmate.pharmacy.feature.hospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.BillBody;
import in.medmate.pharmacy.application.hospital.HospitalService;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalBody;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalDetailBody;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalList;
import in.medmate.pharmacy.application.hospital.HospitalService.RepaymentBody;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class HospitalControllerTest {

  private final HospitalService hospitals = mock(HospitalService.class);
  private final BillingService billing = mock(BillingService.class);
  private final HospitalController controller = new HospitalController(hospitals, billing);

  @Test
  void routesDelegate() throws Exception {
    UUID id = UUID.randomUUID();
    JsonNode body = new ObjectMapper().readTree("{\"name\":\"City\"}");
    HospitalList list = new HospitalList(List.of());
    HospitalBody created = new HospitalBody(null);
    HospitalDetailBody detail = new HospitalDetailBody(null, List.of());
    RepaymentBody repayment = new RepaymentBody(null);
    BillBody bill = new BillBody(null);
    when(hospitals.list("city")).thenReturn(list);
    when(hospitals.create(body)).thenReturn(created);
    when(hospitals.get(id)).thenReturn(detail);
    when(hospitals.patch(id, body)).thenReturn(created);
    when(hospitals.repay(id, "pay-1", body)).thenReturn(repayment);
    when(billing.chargeHospital(id, "bill-1", body)).thenReturn(bill);

    assertThat(controller.list("city").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list("city").getBody().data()).isSameAs(list);
    assertThat(controller.create(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create(body).getBody().data()).isSameAs(created);
    assertThat(controller.get(id).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.get(id).getBody().data()).isSameAs(detail);
    assertThat(controller.patch(id, body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.patch(id, body).getBody().data()).isSameAs(created);
    assertThat(controller.repay(id, "pay-1", body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.repay(id, "pay-1", body).getBody().data()).isSameAs(repayment);
    assertThat(controller.bill(id, "bill-1", body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.bill(id, "bill-1", body).getBody().data()).isSameAs(bill);
  }
}
