package in.medmate.pharmacy.application.leads;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.leads.LeadService.Detail;
import in.medmate.pharmacy.application.leads.LeadService.LeadBody;
import in.medmate.pharmacy.application.leads.LeadService.LeadList;
import in.medmate.pharmacy.application.leads.LeadService.Summary;
import in.medmate.pharmacy.domain.leads.LeadRules;
import in.medmate.pharmacy.domain.leads.WebsiteLead;
import in.medmate.pharmacy.persistence.leads.WebsiteLeadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

class LeadServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");

  private WebsiteLeadRepository leads;
  private LeadService service;

  @BeforeEach
  void setUp() {
    leads = mock(WebsiteLeadRepository.class);
    service =
        new LeadService(
            leads, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)), audit, 2, Duration.ofHours(1));
    when(leads.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    CurrentPrincipal.clear();
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void createStoresANewLeadAndRepeatsAreNotRejected() {
    when(leads.countByClientIpAndCreatedAtGreaterThanEqual(anyString(), any())).thenReturn(0L);
    Map<String, Object> body = contact();
    body.put("status", "contacted");
    Optional<LeadBody> created = service.create(body, " 203.0.113.10 ");
    service.create(body, "203.0.113.10");

    ArgumentCaptor<WebsiteLead> saved = ArgumentCaptor.forClass(WebsiteLead.class);
    ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
    verify(leads, times(2)).save(saved.capture());
    verify(leads, times(2))
        .countByClientIpAndCreatedAtGreaterThanEqual(eq("203.0.113.10"), since.capture());
    assertThat(since.getAllValues()).containsOnly(NOW.minus(Duration.ofHours(1)));
    WebsiteLead row = saved.getAllValues().getFirst();
    assertThat(row.getStatus()).isEqualTo("new");
    assertThat(row.getClientIp()).isEqualTo("203.0.113.10");
    assertThat(row.getMarkedBy()).isNull();
    assertThat(row.getMarkedAt()).isNull();
    assertThat(row.getPhone()).isNull();
    assertThat(row.getNotes()).hasSize(2000);
    Detail lead = created.orElseThrow().lead();
    assertThat(lead.id()).isEqualTo(row.getId());
    assertThat(lead.site()).isEqualTo("nammamedmate");
    assertThat(lead.type()).isEqualTo("contact");
    assertThat(lead.status()).isEqualTo("new");
    assertThat(lead.createdAt()).isEqualTo(NOW);
    assertThat(lead.name()).isEqualTo("Example Person");
    assertThat(lead.phone()).isNull();
    assertThat(lead.email()).isEqualTo("person@example.com");
    assertThat(lead.pharmacyName()).isNull();
    assertThat(lead.cityPincode()).isNull();
    assertThat(lead.area()).isNull();
    assertThat(lead.city()).isNull();
    assertThat(lead.preferredTime()).isNull();
    assertThat(lead.monthlySales()).isNull();
    assertThat(lead.subject()).isEqualTo("Order issue");
    assertThat(lead.message()).isEqualTo("Need help");
    assertThat(lead.source()).isEqualTo("home");
    assertThat(lead.notes()).hasSize(2000);
    assertThat(lead.plan()).isNull();
    assertThat(lead.consent()).isFalse();
    assertThat(lead.markedBy()).isNull();
    assertThat(lead.markedAt()).isNull();
  }

  @Test
  void blankAddressSharesOneBucket() {
    when(leads.countByClientIpAndCreatedAtGreaterThanEqual(anyString(), any())).thenReturn(1L);
    assertThat(service.create(contact(), null)).isPresent();
    assertThat(service.create(contact(), "  ")).isPresent();
    verify(leads, times(2)).countByClientIpAndCreatedAtGreaterThanEqual(eq(""), any());
  }

  @Test
  void honeypotDoesNotInsertOrCount() {
    Map<String, Object> body = contact();
    body.put("companyWebsite", "x".repeat(201));
    assertThat(service.create(body, "203.0.113.10")).isEmpty();
    verify(leads, never()).save(any());
    verify(leads, never()).countByClientIpAndCreatedAtGreaterThanEqual(anyString(), any());
  }

  @Test
  void invalidCreateDoesNotInsert() {
    assertThatThrownBy(() -> service.create(null, "203.0.113.10"))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.LEAD);
    assertThatThrownBy(() -> service.create(Map.of(), "203.0.113.10"))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.LEAD);
    verify(leads, never()).save(any());
  }

  @Test
  void publicPostStopsAtTheCap() {
    when(leads.countByClientIpAndCreatedAtGreaterThanEqual(eq("203.0.113.10"), any()))
        .thenReturn(2L);
    assertThatThrownBy(() -> service.create(contact(), "203.0.113.10"))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.RATE)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    verify(leads, never()).save(any());
  }

  @Test
  void listUsesTheFixedOrderAndRejectsAHugePage() {
    signIn(AccountKind.ADMIN, false, List.of());
    WebsiteLead row = WebsiteLead.create(LeadRules.parse(contact()), "203.0.113.10", NOW);
    when(leads.search(
            nullable(String.class), nullable(String.class), nullable(String.class), any()))
        .thenReturn(
            new PageImpl<>(List.of(row), org.springframework.data.domain.PageRequest.of(0, 25), 1));

    LeadList listed = service.list(" 2 ", " 1 ", " new ", " nammamedmate ", " contact ");
    assertThat(listed.page()).isEqualTo(2);
    assertThat(listed.size()).isEqualTo(1);
    assertThat(listed.total()).isEqualTo(1);
    Summary summary = listed.leads().getFirst();
    assertThat(summary.id()).isEqualTo(row.getId());
    assertThat(summary.site()).isEqualTo("nammamedmate");
    assertThat(summary.type()).isEqualTo("contact");
    assertThat(summary.status()).isEqualTo("new");
    assertThat(summary.name()).isEqualTo("Example Person");
    assertThat(summary.phone()).isNull();
    assertThat(summary.email()).isEqualTo("person@example.com");
    assertThat(summary.createdAt()).isEqualTo(NOW);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(leads).search(eq("new"), eq("nammamedmate"), eq("contact"), pageable.capture());
    assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
    assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
    assertThat(pageable.getValue().getSort().toList())
        .extracting(Sort.Order::getProperty)
        .containsExactly("createdAt", "id");
    assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection())
        .isEqualTo(Sort.Direction.ASC);
    assertThat(pageable.getValue().getSort().getOrderFor("id").getDirection())
        .isEqualTo(Sort.Direction.ASC);

    when(leads.search(
            nullable(String.class), nullable(String.class), nullable(String.class), any()))
        .thenReturn(new PageImpl<>(List.of()));
    LeadList empty = service.list(null, null, null, " ", null);
    verify(leads).search(isNull(), isNull(), isNull(), pageable.capture());
    assertThat(pageable.getValue().getSort())
        .isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    assertThat(empty.leads()).isEmpty();
    assertThat(empty.page()).isEqualTo(1);
    assertThat(empty.size()).isEqualTo(25);
    assertThat(empty.total()).isZero();

    assertThatThrownBy(() -> service.list("2147483647", "2", null, null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.PAGE);
    assertThatThrownBy(() -> service.list("1", "25", "closed", null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.STATUS);
    assertThatThrownBy(() -> service.list("1", "25", null, "other", null))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.SITE);
    assertThatThrownBy(() -> service.list("1", "25", null, null, "nope"))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.FORM);
  }

  @Test
  void readAndMarkStoreTheActor() {
    UUID accountId = signIn(AccountKind.PLATFORM_STAFF, false, List.of("support"));
    WebsiteLead row = WebsiteLead.create(LeadRules.parse(contact()), "203.0.113.10", NOW);
    when(leads.findById(row.getId())).thenReturn(Optional.of(row));
    when(leads.lockById(row.getId())).thenReturn(Optional.of(row));

    Detail read = service.read(row.getId()).lead();
    assertThat(read.id()).isEqualTo(row.getId());
    assertThat(read.markedBy()).isNull();

    Detail contacted = service.mark(row.getId(), Map.of("status", "contacted")).lead();
    assertThat(contacted.status()).isEqualTo("contacted");
    assertThat(contacted.markedBy()).isEqualTo(accountId);
    assertThat(contacted.markedAt()).isEqualTo(NOW);

    signIn(AccountKind.PLATFORM_STAFF, false, List.of("sales"));
    Detail again = service.mark(row.getId(), Map.of("status", " new ")).lead();
    assertThat(again.status()).isEqualTo("new");
    assertThat(again.markedBy()).isNotNull();
    assertThat(again.markedAt()).isEqualTo(NOW);
  }

  @Test
  void unknownIdIsNotFound() {
    signIn(AccountKind.ADMIN, false, List.of());
    UUID id = UUID.randomUUID();
    when(leads.findById(id)).thenReturn(Optional.empty());
    when(leads.lockById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.read(id))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.MISSING);
    assertThatThrownBy(() -> service.mark(id, Map.of("status", "contacted")))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.MISSING);
    assertThatThrownBy(() -> service.mark(id, Map.of("status", "closed")))
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.STATUS);
  }

  @Test
  void otherAccountsAreForbiddenAndAMissingSessionIsUnauthorized() {
    assertThatThrownBy(() -> service.list(null, null, null, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    signIn(AccountKind.CUSTOMER, false, List.of());
    assertForbidden(() -> service.read(UUID.randomUUID()));
    signIn(AccountKind.PLATFORM_STAFF, false, List.of("finance"));
    assertForbidden(() -> service.list(null, null, null, null, null));
    signIn(AccountKind.ADMIN, true, List.of());
    assertForbidden(() -> service.list(null, null, null, null, null));
    signIn(AccountKind.PHARMACY_OWNER, false, List.of());
    assertForbidden(() -> service.mark(UUID.randomUUID(), Map.of("status", "new")));
    verify(leads, never()).search(any(), any(), any(), any());
  }

  @Test
  void entityConstructor() throws Exception {
    Constructor<?> constructor = WebsiteLead.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static void assertForbidden(Runnable call) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .hasMessage(LeadRules.FORBIDDEN)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.FORBIDDEN);
  }

  private static UUID signIn(AccountKind kind, boolean disabled, List<String> subtypes) {
    UUID accountId = UUID.randomUUID();
    CurrentPrincipal.set(
        new Principal(accountId, kind, null, disabled, false, null, List.of(), subtypes));
    return accountId;
  }

  private static Map<String, Object> contact() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", "nammamedmate");
    body.put("type", "contact");
    body.put("name", "Example Person");
    body.put("email", "person@example.com");
    body.put("subject", "Order issue");
    body.put("message", "Need help");
    body.put("source", "home");
    body.put("notes", "n".repeat(2000));
    body.put("consent", false);
    return body;
  }
}
