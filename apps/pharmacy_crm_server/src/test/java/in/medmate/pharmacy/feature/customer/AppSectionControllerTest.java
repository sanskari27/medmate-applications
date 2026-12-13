package in.medmate.pharmacy.feature.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.customer.AppSectionService;
import in.medmate.pharmacy.application.customer.AppSectionService.CategoryView;
import in.medmate.pharmacy.application.customer.AppSectionService.ImageView;
import in.medmate.pharmacy.application.customer.AppSectionService.SectionBody;
import in.medmate.pharmacy.application.customer.AppSectionService.SectionList;
import in.medmate.pharmacy.application.customer.AppSectionService.SectionView;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AppSectionControllerTest {

  private final AppSectionService sections = mock(AppSectionService.class);
  private final AppSectionController controller = new AppSectionController(sections);

  @Test
  void routesDelegateToTheService() throws Exception {
    var node = new ObjectMapper().readTree("{\"title\":\"Seasonal\"}");
    UUID id = UUID.randomUUID();
    SectionView view =
        new SectionView(
            id,
            "Seasonal",
            1,
            true,
            List.of(
                new CategoryView(
                    id, "Pain", 0, List.of(new ImageView(id, "https://cdn.example/a.png")))));
    SectionBody body = new SectionBody(view);
    SectionList list = new SectionList(List.of(view));
    when(sections.list()).thenReturn(list);
    when(sections.create(node)).thenReturn(body);
    when(sections.update(id, node)).thenReturn(body);
    when(sections.published()).thenReturn(list);

    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list().getBody().data().sections()).containsExactly(view);
    assertThat(controller.create(node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create(node).getBody().data().section().title()).isEqualTo("Seasonal");
    assertThat(controller.update(id, node).getBody().data().section().published()).isTrue();
    assertThat(controller.published().getBody().data().sections().get(0).categories()).hasSize(1);
  }
}
