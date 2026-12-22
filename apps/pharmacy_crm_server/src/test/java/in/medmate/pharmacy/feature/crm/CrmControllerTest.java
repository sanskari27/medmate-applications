package in.medmate.pharmacy.feature.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.crm.PatientService.Analytics;
import in.medmate.pharmacy.application.crm.PatientService.CampaignBody;
import in.medmate.pharmacy.application.crm.PatientService.CampaignList;
import in.medmate.pharmacy.application.crm.PatientService.CampaignView;
import in.medmate.pharmacy.application.crm.PatientService.FeedbackBody;
import in.medmate.pharmacy.application.crm.PatientService.FeedbackList;
import in.medmate.pharmacy.application.crm.PatientService.FeedbackView;
import in.medmate.pharmacy.application.crm.PatientService.PatientBody;
import in.medmate.pharmacy.application.crm.PatientService.PatientPage;
import in.medmate.pharmacy.application.crm.PatientService.RedemptionBody;
import in.medmate.pharmacy.application.crm.PatientService.RedemptionView;
import in.medmate.pharmacy.application.crm.PatientService.ReminderBody;
import in.medmate.pharmacy.application.crm.PatientService.ReminderList;
import in.medmate.pharmacy.application.crm.PatientService.ReminderView;
import in.medmate.pharmacy.application.crm.PatientService.RepaymentBody;
import in.medmate.pharmacy.application.crm.PatientService.RepaymentView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CrmControllerTest {

  private final PatientService patients = mock(PatientService.class);
  private final CrmController controller = new CrmController(patients);

  @Test
  void routesDelegateAndExportIsCsv() throws Exception {
    PatientPage page = new PatientPage(List.of(), null, List.of(), 1, 25, 0);
    PatientBody body = mock(PatientBody.class);
    ReminderView reminder =
        new ReminderView(
            UUID.randomUUID(), "9999999999", "refill", "sms", Instant.EPOCH, "pending", null);
    when(patients.list(
            "1", "25", "ada", "spent", "credit", null, null, null, null, null, null, null, null,
            null))
        .thenReturn(page);
    when(patients.export("ada", "spent", "credit")).thenReturn("phone,name\n");
    when(patients.get("9999999999")).thenReturn(body);
    when(patients.patch("9999999999", null)).thenReturn(body);
    when(patients.repay("9999999999", "key", null))
        .thenReturn(
            new RepaymentBody(
                new RepaymentView("CR-001", "9999999999", "10.00", "upi", null, Instant.EPOCH)));
    when(patients.remind("9999999999", null)).thenReturn(new ReminderBody(reminder));
    when(patients.redeem("9999999999"))
        .thenReturn(
            new RedemptionBody(
                new RedemptionView(UUID.randomUUID(), "9999999999", 2, Instant.EPOCH)));
    when(patients.feedback("9999999999", null))
        .thenReturn(
            new FeedbackBody(
                new FeedbackView(UUID.randomUUID(), "9999999999", 5, 9, "Quick", Instant.EPOCH)));
    when(patients.campaigns()).thenReturn(new CampaignList(List.of()));
    when(patients.addCampaign(null))
        .thenReturn(
            new CampaignBody(
                new CampaignView(
                    UUID.randomUUID(),
                    "All blast",
                    "all",
                    "whatsapp",
                    "Hi",
                    null,
                    0,
                    Instant.EPOCH,
                    "pending",
                    null),
                null));
    when(patients.reminders()).thenReturn(new ReminderList(List.of(reminder)));
    when(patients.feedbackList()).thenReturn(new FeedbackList(List.of()));
    when(patients.analytics()).thenReturn(new Analytics("0.00", 0, 0, "0.00", 0, List.of()));

    assertThat(
            controller
                .list(
                    "1", "25", "ada", "spent", "credit", null, null, null, null, null, null, null,
                    null, null)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .list(
                    "1", "25", "ada", "spent", "credit", null, null, null, null, null, null, null,
                    null, null)
                .getBody()
                .data())
        .isEqualTo(page);
    var exported = controller.export("ada", "spent", "credit");
    assertThat(exported.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(exported.getHeaders().getContentType().toString()).contains("text/csv");
    assertThat(exported.getBody()).isEqualTo("phone,name\n");
    assertThat(controller.get("9999999999").getBody().data()).isEqualTo(body);
    assertThat(controller.patch("9999999999", null).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.repay("9999999999", "key", null).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.remind("9999999999", null).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.redeem("9999999999").getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.feedback("9999999999", null).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.campaigns().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.addCampaign(null).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.addCampaign(null).getBody().data().first()).isNull();
    assertThat(controller.reminders().getBody().data().reminders()).hasSize(1);
    assertThat(controller.feedbackList().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.analytics().getBody().data().campaignSales()).isEqualTo("0.00");
    ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    assertThat(mapper.writeValueAsString(controller.repay("9999999999", "key", null).getBody()))
        .contains("\"amount\":\"10.00\"");
  }
}
