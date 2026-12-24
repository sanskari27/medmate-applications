package in.medmate.pharmacy.feature.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.support.SupportService;
import in.medmate.pharmacy.application.support.SupportService.CaseDetail;
import in.medmate.pharmacy.application.support.SupportService.CasePage;
import in.medmate.pharmacy.application.support.SupportService.FaqView;
import in.medmate.pharmacy.application.support.SupportService.ImageFile;
import in.medmate.pharmacy.application.support.SupportService.MessageView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

class SupportControllerTest {

  private final SupportService support = mock(SupportService.class);
  private final SupportController controller = new SupportController(support);

  @Test
  void routesDelegateToTheService() {
    FaqView faq = new FaqView(UUID.randomUUID(), "Q", "A", 1, true);
    when(support.faqs()).thenReturn(List.of(faq));
    when(support.createFaq(Map.of())).thenReturn(faq);
    when(support.updateFaq(faq.id(), Map.of())).thenReturn(faq);
    when(support.reorder(Map.of())).thenReturn(List.of(faq));
    CaseDetail detail =
        new CaseDetail(
            UUID.randomUUID(),
            "TKT-1",
            null,
            "",
            "",
            "S",
            "Other",
            "waiting",
            null,
            null,
            Instant.parse("2026-12-13T08:00:00Z"),
            null,
            null,
            null,
            List.of());
    CasePage page = new CasePage(List.of(), 1, 25, 0);
    MessageView message =
        new MessageView(
            UUID.randomUUID(), UUID.randomUUID(), "", "Hi", detail.createdAt(), false, null);
    when(support.create(Map.of())).thenReturn(detail);
    when(support.list("1", "25", null)).thenReturn(page);
    when(support.get(detail.id())).thenReturn(detail);
    when(support.reply(detail.id(), Map.of())).thenReturn(message);
    MultipartFile image = mock(MultipartFile.class);
    when(support.reply(detail.id(), "Hi", image)).thenReturn(message);
    when(support.claim(detail.id())).thenReturn(detail);
    when(support.resolve(detail.id())).thenReturn(detail);
    when(support.image(message.id())).thenReturn(new ImageFile(new byte[] {1, 2}, "image/webp"));

    assertThat(controller.faqs().getBody().data()).containsExactly(faq);
    assertThat(controller.createFaq(Map.of()).getBody().data()).isEqualTo(faq);
    assertThat(controller.updateFaq(faq.id(), Map.of()).getBody().data()).isEqualTo(faq);
    assertThat(controller.reorder(Map.of()).getBody().data()).containsExactly(faq);
    assertThat(controller.create(Map.of()).getBody().data()).isEqualTo(detail);
    assertThat(controller.list("1", "25", null).getBody().data()).isEqualTo(page);
    assertThat(controller.one(detail.id()).getBody().data()).isEqualTo(detail);
    assertThat(controller.reply(detail.id(), Map.of()).getBody().data()).isEqualTo(message);
    assertThat(controller.replyFile(detail.id(), "Hi", image).getBody().data()).isEqualTo(message);
    assertThat(controller.claim(detail.id()).getBody().data()).isEqualTo(detail);
    assertThat(controller.resolve(detail.id()).getBody().data()).isEqualTo(detail);
    assertThat(controller.image(message.id()).getBody()).containsExactly(1, 2);
    assertThat(controller.image(message.id()).getHeaders().getContentType())
        .isEqualTo(MediaType.parseMediaType("image/webp"));
    verify(support).reply(detail.id(), "Hi", image);
  }
}
