package in.medmate.pharmacy.feature.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.care.CareService;
import in.medmate.pharmacy.application.care.CareService.DoseBody;
import in.medmate.pharmacy.application.care.CareService.DoseView;
import in.medmate.pharmacy.application.care.CareService.MedicineBody;
import in.medmate.pharmacy.application.care.CareService.MemberBody;
import in.medmate.pharmacy.application.care.CareService.MemberList;
import in.medmate.pharmacy.application.care.CareService.MemberView;
import in.medmate.pharmacy.application.care.CareService.PrescriptionBody;
import in.medmate.pharmacy.application.care.CareService.PrescriptionItem;
import in.medmate.pharmacy.application.care.CareService.PrescriptionList;
import in.medmate.pharmacy.application.care.CareService.PrescriptionView;
import in.medmate.pharmacy.application.care.CareService.RefillBody;
import in.medmate.pharmacy.application.care.CareService.ScheduledBody;
import in.medmate.pharmacy.application.care.CareViews;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CareControllerTest {

  private final CareService care = mock(CareService.class);
  private final CareController controller = new CareController(care);

  @Test
  void routesDelegateToTheService() throws Exception {
    var body = new ObjectMapper().readTree("{}");
    UUID id = UUID.randomUUID();
    MemberView member =
        new MemberView(id, "Asha", "self", null, null, List.of(), List.of(), null, true, 0, 0, 0);
    MemberList family = new MemberList("2026-12-08", List.of(member));
    MemberBody one = new MemberBody(member);
    DoseBody dose = new DoseBody(new DoseView(id, "taken"));
    MedicineBody medicine =
        new MedicineBody(
            new CareService.MedicineView(
                id,
                id,
                null,
                "Tablet",
                BigDecimal.ONE,
                "tablet",
                "after",
                "1111111",
                "2026-12-08",
                null,
                BigDecimal.TEN,
                BigDecimal.ONE,
                true,
                null,
                List.of("08:00"),
                10));
    PrescriptionBody prescription =
        new PrescriptionBody(new PrescriptionView(id, "Clinic", "2026-12-01", List.of()));
    CareViews.Board board =
        new CareViews.Board(
            "2026-12-08",
            "2026-12-08",
            null,
            List.of(),
            new CareViews.Progress(0, 0, 0, null),
            List.of(),
            null,
            List.of(),
            List.of(),
            null);
    when(care.listMembers()).thenReturn(family);
    when(care.createMember(body)).thenReturn(one);
    when(care.member(id)).thenReturn(one);
    when(care.updateMember(id, body)).thenReturn(one);
    when(care.board("member", "2026-12-08")).thenReturn(board);
    when(care.mark(id, "taken")).thenReturn(dose);
    when(care.mark(id, "skipped")).thenReturn(new DoseBody(new DoseView(id, "skipped")));
    when(care.mark(id, "pending")).thenReturn(new DoseBody(new DoseView(id, "pending")));
    when(care.createMedicine(body)).thenReturn(medicine);
    when(care.medicine(id)).thenReturn(medicine);
    when(care.updateMedicine(id, body)).thenReturn(medicine);
    when(care.complete(id)).thenReturn(medicine);
    when(care.refill(id)).thenReturn(new RefillBody(true));
    when(care.createPrescription(body)).thenReturn(prescription);
    when(care.listPrescriptions())
        .thenReturn(
            new PrescriptionList(List.of(new PrescriptionItem(id, "Clinic", "2026-12-01", true))));
    when(care.prescription(id)).thenReturn(prescription);
    when(care.schedule(id, body)).thenReturn(new ScheduledBody(1));

    assertThat(controller.family().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.family().getBody().data().members()).hasSize(1);
    assertThat(controller.createMember(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.member(id).getBody().data().member().displayName()).isEqualTo("Asha");
    assertThat(controller.updateMember(id, body).getBody().data().member().relation())
        .isEqualTo("self");
    assertThat(controller.dosage("member", "2026-12-08").getBody().data().today())
        .isEqualTo("2026-12-08");
    assertThat(controller.taken(id).getBody().data().dose().status()).isEqualTo("taken");
    assertThat(controller.skipped(id).getBody().data().dose().status()).isEqualTo("skipped");
    assertThat(controller.pending(id).getBody().data().dose().status()).isEqualTo("pending");
    assertThat(controller.createMedicine(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.medicine(id).getBody().data().medicine().name()).isEqualTo("Tablet");
    assertThat(controller.updateMedicine(id, body).getBody().data().medicine().supplyDays())
        .isEqualTo(10);
    assertThat(controller.complete(id).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.refill(id).getBody().data().created()).isTrue();
    assertThat(controller.createPrescription(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.prescriptions().getBody().data().prescriptions()).hasSize(1);
    assertThat(controller.prescription(id).getBody().data().prescription().source())
        .isEqualTo("Clinic");
    assertThat(controller.schedule(id, body).getBody().data().scheduled()).isEqualTo(1);
  }
}
