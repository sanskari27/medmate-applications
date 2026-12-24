package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.customer.AppSection;
import in.medmate.pharmacy.domain.customer.AppSectionCategory;
import in.medmate.pharmacy.domain.customer.AppSectionImage;
import in.medmate.pharmacy.domain.customer.SectionRules;
import in.medmate.pharmacy.persistence.customer.AppSectionCategoryRepository;
import in.medmate.pharmacy.persistence.customer.AppSectionImageRepository;
import in.medmate.pharmacy.persistence.customer.AppSectionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;

class AppSectionServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AppSectionRepository sections = mock(AppSectionRepository.class);
  private final AppSectionCategoryRepository categories = mock(AppSectionCategoryRepository.class);
  private final AppSectionImageRepository images = mock(AppSectionImageRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final AppSectionService service =
      new AppSectionService(sections, categories, images, clock, audit);
  private final UUID accountId = UUID.randomUUID();
  private final List<AppSection> sectionRows = new ArrayList<>();
  private final List<AppSectionCategory> categoryRows = new ArrayList<>();
  private final List<AppSectionImage> imageRows = new ArrayList<>();

  @BeforeEach
  void setUp() {
    sectionRows.clear();
    categoryRows.clear();
    imageRows.clear();
    when(sections.save(any()))
        .thenAnswer(
            invocation -> {
              AppSection row = invocation.getArgument(0);
              sectionRows.remove(row);
              sectionRows.add(row);
              return row;
            });
    Answer<Optional<AppSection>> stored =
        invocation ->
            sectionRows.stream()
                .filter(row -> row.getId().equals(invocation.getArgument(0)))
                .findFirst();
    when(sections.findById(any())).thenAnswer(stored);
    when(sections.lockById(any())).thenAnswer(stored);
    when(sections.findByPublishedTrueOrderByPositionAscTitleKeyAscIdAsc())
        .thenAnswer(invocation -> sectionRows.stream().filter(AppSection::isPublished).toList());
    when(sections.findAllByOrderByPositionAscTitleKeyAscIdAsc())
        .thenAnswer(invocation -> List.copyOf(sectionRows));
    when(sections.existsByTitleKeyAndIdNot(any(), any())).thenReturn(false);
    when(categories.save(any()))
        .thenAnswer(
            invocation -> {
              AppSectionCategory row = invocation.getArgument(0);
              categoryRows.add(row);
              return row;
            });
    when(categories.findBySectionIdInOrderByPositionAsc(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return categoryRows.stream().filter(row -> ids.contains(row.getSectionId())).toList();
            });
    when(images.save(any()))
        .thenAnswer(
            invocation -> {
              AppSectionImage row = invocation.getArgument(0);
              imageRows.add(row);
              return row;
            });
    when(images.findByCategoryIdInOrderByPositionAsc(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return imageRows.stream().filter(row -> ids.contains(row.getCategoryId())).toList();
            });
    doAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              imageRows.removeIf(row -> ids.contains(row.getCategoryId()));
              return null;
            })
        .when(images)
        .deleteByCategoryIdIn(any());
    doAnswer(
            invocation -> {
              UUID sectionId = invocation.getArgument(0);
              categoryRows.removeIf(row -> row.getSectionId().equals(sectionId));
              return null;
            })
        .when(categories)
        .deleteBySectionId(any());
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void staffPublishSectionsAndCustomersReadThem() throws Exception {
    admin();
    assertThat(service.list().sections()).isEmpty();
    var created =
        service.create(
            JSON.readTree(
                "{\"title\":\"Seasonal\",\"published\":true,\"categories\":[{\"name\":\"Pain\",\"images\":[\"https://cdn.example/a.png\"]}]}"));
    assertThat(created.section().title()).isEqualTo("Seasonal");
    assertThat(created.section().published()).isTrue();
    assertThat(created.section().categories()).hasSize(1);
    assertThat(created.section().categories().get(0).images()).hasSize(1);
    customer();
    assertThat(service.published().sections()).hasSize(1);
    admin();
    var hidden =
        service.create(
            JSON.readTree("{\"title\":\"Draft\",\"published\":false,\"categories\":[]}"));
    customer();
    assertThat(service.published().sections()).hasSize(1);
    admin();
    var shown =
        service.update(
            hidden.section().id(),
            JSON.readTree(
                "{\"title\":\"Draft\",\"published\":true,\"categories\":[{\"name\":\"Care\"}]}"));
    assertThat(shown.section().categories()).hasSize(1);
    assertThat(shown.section().categories().get(0).images()).isEmpty();
    assertThat(service.list().sections()).hasSize(2);
    customer();
    assertThat(service.published().sections()).hasSize(2);
  }

  @Test
  void duplicateNamesAndMissingSectionsAreRejected() throws Exception {
    admin();
    when(sections.existsByTitleKeyAndIdNot(any(), any())).thenReturn(true);
    assertThatThrownBy(() -> service.create(JSON.readTree("{\"title\":\"Seasonal\"}")))
        .hasMessage(SectionRules.NAME_TAKEN);
    when(sections.existsByTitleKeyAndIdNot(any(), any())).thenReturn(false);
    var created = service.create(JSON.readTree("{\"title\":\"Seasonal\",\"published\":true}"));
    when(sections.existsByTitleKeyAndIdNot(any(), any())).thenReturn(true);
    assertThatThrownBy(
            () -> service.update(created.section().id(), JSON.readTree("{\"title\":\"Other\"}")))
        .hasMessage(SectionRules.NAME_TAKEN);
    assertThatThrownBy(
            () -> service.update(UUID.randomUUID(), JSON.readTree("{\"title\":\"Other\"}")))
        .hasMessage(SectionRules.NOT_FOUND);
    customer();
    assertThatThrownBy(() -> service.list()).isInstanceOf(ApiException.class);
    admin();
    assertThatThrownBy(() -> service.published())
        .hasMessage(in.medmate.pharmacy.domain.customer.CustomerAccess.DENIED);
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of("sales")));
    assertThat(service.list().sections()).hasSize(1);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.published()).isInstanceOf(ApiException.class);
  }

  private void admin() {
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
  }

  private void customer() {
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
  }
}
