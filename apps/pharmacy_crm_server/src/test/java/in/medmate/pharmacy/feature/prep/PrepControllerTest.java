package in.medmate.pharmacy.feature.prep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.prep.PrepService;
import in.medmate.pharmacy.application.prep.PrepService.Created;
import in.medmate.pharmacy.application.prep.PrepService.Detail;
import in.medmate.pharmacy.application.prep.PrepService.ExportFile;
import in.medmate.pharmacy.application.prep.PrepService.Sheet;
import in.medmate.pharmacy.application.prep.PrepService.SheetList;
import in.medmate.pharmacy.application.prep.PrepService.Summary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class PrepControllerTest {

  private final PrepService prep = mock(PrepService.class);
  private final PrepController controller = new PrepController(prep);

  @Test
  void routesDelegate() throws Exception {
    UUID id = UUID.randomUUID();
    Summary summary = new Summary(id, "City opening", 0, Instant.parse("2026-11-15T08:00:00Z"));
    Created created = new Created(summary);
    SheetList page = new SheetList(List.of(summary));
    Sheet sheet = new Sheet(new Detail(id, "City opening", summary.updatedAt(), List.of()));
    JsonNode body = new ObjectMapper().readTree("{\"name\":\"City opening\"}");
    when(prep.list()).thenReturn(page);
    when(prep.create(body)).thenReturn(created);
    when(prep.get(id)).thenReturn(sheet);
    when(prep.rename(id, body)).thenReturn(created);
    when(prep.replace(id, body)).thenReturn(sheet);
    when(prep.export(id))
        .thenReturn(new ExportFile("city-opening.csv", "# This file is not a goods receipt.\n"));

    assertThat(controller.create(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create(body).getBody().success()).isTrue();
    assertThat(controller.create(body).getBody().data().list().name()).isEqualTo("City opening");
    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list().getBody().data().lists()).hasSize(1);
    assertThat(controller.get(id).getBody().data().list().id()).isEqualTo(id);
    assertThat(controller.rename(id, body).getBody().data().list().lineCount()).isZero();
    assertThat(controller.replace(id, body).getStatusCode()).isEqualTo(HttpStatus.OK);
    var deleted = controller.delete(id);
    assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(deleted.getBody()).isNull();
    verify(prep).delete(id);

    var file = controller.export(id);
    assertThat(file.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(file.getHeaders().getContentType().toString()).contains("text/csv");
    assertThat(file.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
        .isEqualTo("attachment; filename=\"city-opening.csv\"");
    assertThat(file.getBody()).contains("This file is not a goods receipt.");
  }
}
