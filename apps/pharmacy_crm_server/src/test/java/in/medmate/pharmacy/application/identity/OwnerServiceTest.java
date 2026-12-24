package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.payouts.PayoutHolds;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft;
import in.medmate.pharmacy.domain.identity.PharmacyBlockRequest;
import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import in.medmate.pharmacy.domain.identity.ReviewDecision;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyBlockRequestRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.ReviewDecisionRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;

@MockitoSettings(strictness = Strictness.LENIENT)
class OwnerServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);
  private final HealthAccessRepository views = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(views, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final UUID ownerId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final PharmacyBlockRequestRepository blocks = mock(PharmacyBlockRequestRepository.class);
  private final ReviewDecisionRepository reviews = mock(ReviewDecisionRepository.class);
  private final PharmacyDocumentRepository documents = mock(PharmacyDocumentRepository.class);
  private Account owner;
  private Pharmacy pharmacy;
  private OwnerService service;

  @BeforeEach
  void setUp() {
    owner = new Account(ownerId, "+919800000001", "pharmacy", "Ada", NOW);
    pharmacy = new Pharmacy(pharmacyId, ownerId, NOW);
    pharmacy.applySubmission(draft(), NOW);
    service =
        new OwnerService(
            pharmacies,
            accounts,
            blocks,
            reviews,
            documents,
            new AccountViews(),
            access,
            new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            audit,
            mock(PayoutHolds.class));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId)).thenReturn(Optional.of(owner));
    when(blocks.findByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(Optional.empty());
    when(blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(false);
    when(reviews.findByPharmacyIdOrderByCreatedAtAsc(pharmacyId)).thenReturn(List.of());
    when(blocks.findByPharmacyIdAndStatusNotOrderByRequestedAtAsc(pharmacyId, "open"))
        .thenReturn(List.of());
    when(documents.findByPharmacyId(pharmacyId)).thenReturn(List.of());
    when(accounts.lockById(any()))
        .thenAnswer(call -> accounts.findById(call.getArgument(0, UUID.class)));
  }

  @Test
  void listsOwnersInEachBlockState() {
    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    assertThatThrownBy(() -> service.list(customer, null, null, null, null, null, null))
        .hasMessage("Pharmacy owners are not available");
    assertThatThrownBy(() -> service.list(reader(), "0", "10", null, null, null, null))
        .hasMessage("Page is not valid");

    Account blockedOwner = new Account(UUID.randomUUID(), "+919800000002", "pharmacy", "Bea", NOW);
    blockedOwner.setDisabled(true);
    Pharmacy blocked = new Pharmacy(UUID.randomUUID(), blockedOwner.getId(), NOW);
    blocked.applySubmission(draft(), NOW);
    Account clearOwner = new Account(UUID.randomUUID(), "+919800000003", "pharmacy", "Cara", NOW);
    Pharmacy clear = new Pharmacy(UUID.randomUUID(), clearOwner.getId(), NOW);
    clear.applySubmission(draft(), NOW);
    when(accounts.findAllById(any())).thenReturn(List.of(blockedOwner, owner, clearOwner));
    // A blocked owner stays "blocked" even with an open request.
    when(blocks.findByPharmacyIdInAndStatus(any(), eq("open")))
        .thenReturn(List.of(openBlock(blocked.getId()), openBlock(pharmacyId)));
    when(pharmacies.ownersByName(any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of(blocked, pharmacy, clear)));
    OwnerService.Page page = service.list(reader(), "2", "10", null, null, null, null);
    assertThat(page.owners())
        .extracting(OwnerService.Summary::blockState)
        .containsExactly("blocked", "requested", "clear");
    assertThat(page.page()).isEqualTo(2);
    assertThat(page.owners().getFirst().city()).isEqualTo(blocked.getCity());
    assertThat(page.owners().getFirst().createdAt()).isEqualTo(NOW);
  }

  @Test
  void passesTheFiltersToTheQueryAndRefusesUnknownOnes() {
    when(pharmacies.ownersByNewest(any(), any(), any(), any(), any()))
        .thenReturn(new PageImpl<>(List.of()));
    service.list(reader(), null, null, " Sri ", "APPROVED", "clear", "newest");
    verify(pharmacies).ownersByNewest(eq("%sri%"), eq("%sri%"), eq("approved"), eq("clear"), any());
    assertThatThrownBy(() -> service.list(reader(), null, null, null, "held", null, null))
        .hasMessage("Status filter is not recognised");
    assertThatThrownBy(() -> service.list(reader(), null, null, null, null, "open", null))
        .hasMessage("Block filter is not recognised");
    assertThatThrownBy(() -> service.list(reader(), null, null, null, null, null, "city"))
        .hasMessage("Sort is not recognised");
  }

  private PharmacyBlockRequest openBlock(UUID id) {
    return new PharmacyBlockRequest(UUID.randomUUID(), id, "safety", "r", actorId, NOW);
  }

  @Test
  void detailIncludesHistoryAndAnOpenRequest() {
    assertThatThrownBy(
            () ->
                service.detail(
                    new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null), pharmacyId))
        .hasMessage("Pharmacy owners are not available");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.detail(reader(), pharmacyId))
        .hasMessage("Pharmacy was not found");
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(ownerId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.detail(reader(), pharmacyId))
        .hasMessage("Pharmacy was not found");
    when(accounts.findById(ownerId)).thenReturn(Optional.of(owner));

    ReviewDecision named =
        new ReviewDecision(
            UUID.randomUUID(), pharmacyId, "compliance", "approve", null, actorId, NOW);
    ReviewDecision anonymous =
        new ReviewDecision(
            UUID.randomUUID(), pharmacyId, "admin", "reject", "no", UUID.randomUUID(), NOW);
    when(reviews.findByPharmacyIdOrderByCreatedAtAsc(pharmacyId))
        .thenReturn(List.of(named, anonymous));
    Account actor = new Account(actorId, "+919800000009", "staff", "Nina", NOW);
    when(accounts.findById(actorId)).thenReturn(Optional.of(actor));
    PharmacyBlockRequest closed =
        new PharmacyBlockRequest(UUID.randomUUID(), pharmacyId, "safety", "old", actorId, NOW);
    closed.decide("reject", actorId, NOW);
    PharmacyBlockRequest unnamed =
        new PharmacyBlockRequest(UUID.randomUUID(), pharmacyId, "safety", "older", actorId, NOW);
    unnamed.decide("reject", null, NOW);
    when(blocks.findByPharmacyIdAndStatusNotOrderByRequestedAtAsc(pharmacyId, "open"))
        .thenReturn(List.of(closed, unnamed));
    when(documents.findByPharmacyId(pharmacyId))
        .thenReturn(
            List.of(
                new PharmacyDocument(UUID.randomUUID(), pharmacyId, "logo", "key", "image/png")));
    pharmacy.applyProfile(draftWithExtras(), false, NOW);
    OwnerService.Detail without = service.detail(reader(), pharmacyId);
    assertThat(without.request()).isNull();
    assertThat(without.reviews())
        .extracting(OwnerService.ReviewItem::actor)
        .containsExactly("Nina", "");
    assertThat(without.documents()).hasSize(1);
    assertThat(without.extraDetails()).hasSize(1);
    assertThat(without.businessTypes()).isEmpty();
    assertThat(without.latitude()).isEqualTo(12.9);
    assertThat(without.invoicePrefix()).isEqualTo("MM");
    assertThat(without.blockHistory())
        .extracting(OwnerService.BlockItem::requestedBy, OwnerService.BlockItem::decidedBy)
        .containsExactly(tuple("Nina", "Nina"), tuple("Nina", ""));

    // 01 AC-3
    assertThat(service.detail(staff("support"), pharmacyId).extraDetails()).isEmpty();
    pharmacy.applySubmission(draft(), NOW);
    OwnerService.Detail basic = service.detail(staff("support"), pharmacyId);
    assertThat(basic.name()).isEqualTo(without.name());
    assertThat(basic.gstin()).isNull();
    assertThat(basic.pan()).isNull();
    assertThat(basic.drugLicenceNo()).isNull();
    assertThat(basic.fssaiNo()).isNull();
    assertThat(basic.tradeLicenceNo()).isNull();
    assertThat(basic.enableTds()).isNull();
    assertThat(basic.enableTcs()).isNull();
    assertThat(basic.documents()).isEmpty();
    OwnerService.Detail finance = service.detail(staff("finance"), pharmacyId);
    assertThat(finance.pan()).isEqualTo("•••• 234F");
    assertThat(finance.gstin()).isEqualTo("•••• F1Z5");
    assertThat(finance.enableTds()).isFalse();
    assertThat(finance.documents()).hasSize(1);

    PharmacyBlockRequest open =
        new PharmacyBlockRequest(UUID.randomUUID(), pharmacyId, "safety", "licence", actorId, NOW);
    when(blocks.findByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(Optional.of(open));
    assertThat(service.detail(reader(), pharmacyId).request().reason()).isEqualTo("licence");
  }

  @Test
  void blockRequestAndAdminDecisions() {
    Principal admin = new Principal(UUID.randomUUID(), AccountKind.ADMIN, null);
    Principal disabledAdmin =
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, true, false, null, List.of(), List.of());
    assertThatThrownBy(() -> service.requestBlock(admin, pharmacyId, "safety", null))
        .hasMessage("Platform admin decides a block directly.");
    assertThatThrownBy(() -> service.requestBlock(disabledAdmin, pharmacyId, "safety", null))
        .hasMessage("A block request is not allowed");
    assertThatThrownBy(() -> service.requestBlock(staff("support"), pharmacyId, "safety", null))
        .hasMessage("A block request is not allowed");
    assertThatThrownBy(
            () ->
                service.requestBlock(
                    new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null),
                    pharmacyId,
                    "safety",
                    null))
        .hasMessage("A block request is not allowed");
    assertThatThrownBy(() -> service.requestBlock(reader(), pharmacyId, " ", "licence"))
        .hasMessage("Choose a reason from the list.");
    owner.setDisabled(true);
    assertThatThrownBy(() -> service.requestBlock(reader(), pharmacyId, "safety", null))
        .hasMessage("This pharmacy is already blocked.");
    owner.setDisabled(false);
    when(blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(true);
    assertThatThrownBy(() -> service.requestBlock(reader(), pharmacyId, "safety", null))
        .hasMessage("A block request is already open.");
    when(blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(false);
    doThrow(new DataIntegrityViolationException("race")).when(blocks).saveAndFlush(any());
    assertThatThrownBy(() -> service.requestBlock(reader(), pharmacyId, " safety ", null))
        .hasMessage("A block request is already open.");
    doAnswer(invocation -> invocation.getArgument(0)).when(blocks).saveAndFlush(any());
    assertThat(service.requestBlock(reader(), pharmacyId, "safety", null).pharmacyId())
        .isEqualTo(pharmacyId);

    assertThatThrownBy(() -> service.decide(reader(), pharmacyId, UUID.randomUUID(), "approve"))
        .hasMessage("Only platform admin can decide a block");
    assertThatThrownBy(() -> service.decide(admin, pharmacyId, UUID.randomUUID(), "nope"))
        .hasMessage("Decision is required");
    UUID requestId = UUID.randomUUID();
    when(blocks.findById(requestId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.decide(admin, pharmacyId, requestId, "approve"))
        .hasMessage("Block request was not found");
    PharmacyBlockRequest other =
        new PharmacyBlockRequest(requestId, UUID.randomUUID(), "safety", "licence", actorId, NOW);
    when(blocks.findById(requestId)).thenReturn(Optional.of(other));
    assertThatThrownBy(() -> service.decide(admin, pharmacyId, requestId, "approve"))
        .hasMessage("Block request was not found");
    PharmacyBlockRequest request =
        new PharmacyBlockRequest(requestId, pharmacyId, "safety", "licence", actorId, NOW);
    request.decide("reject", actorId, NOW);
    when(blocks.findById(requestId)).thenReturn(Optional.of(request));
    assertThatThrownBy(() -> service.decide(admin, pharmacyId, requestId, "approve"))
        .hasMessage("This block request is not open.");
    PharmacyBlockRequest open =
        new PharmacyBlockRequest(requestId, pharmacyId, "safety", "licence", actorId, NOW);
    when(blocks.findById(requestId)).thenReturn(Optional.of(open));
    assertThat(service.decide(admin, pharmacyId, requestId, "approve").blockState())
        .isEqualTo("blocked");
    assertThat(owner.isDisabled()).isTrue();
    PharmacyBlockRequest reject =
        new PharmacyBlockRequest(UUID.randomUUID(), pharmacyId, "safety", "licence", actorId, NOW);
    when(blocks.findById(reject.getId())).thenReturn(Optional.of(reject));
    owner.setDisabled(false);
    assertThat(service.decide(admin, pharmacyId, reject.getId(), "reject").pharmacyId())
        .isEqualTo(pharmacyId);
    assertThat(owner.isDisabled()).isFalse();

    assertThatThrownBy(() -> service.block(reader(), pharmacyId, "other", "Court order"))
        .hasMessage("Only platform admin can decide a block");
    owner.setDisabled(true);
    assertThatThrownBy(() -> service.block(admin, pharmacyId, "other", "Court order"))
        .hasMessage("This pharmacy is already blocked.");
    owner.setDisabled(false);
    when(blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(true);
    assertThatThrownBy(() -> service.block(admin, pharmacyId, "other", "Court order"))
        .hasMessage("A block request is already open.");
    when(blocks.existsByPharmacyIdAndStatus(pharmacyId, "open")).thenReturn(false);
    assertThat(service.block(admin, pharmacyId, "other", "Court order").blockState())
        .isEqualTo("blocked");

    assertThatThrownBy(() -> service.unblock(reader(), pharmacyId, "Order lifted"))
        .hasMessage("Only platform admin can decide a block");
    owner.setDisabled(false);
    assertThatThrownBy(() -> service.unblock(admin, pharmacyId, "Order lifted"))
        .hasMessage("This pharmacy is not blocked.");
    owner.setDisabled(true);
    assertThat(service.unblock(admin, pharmacyId, "Order lifted").blockState()).isEqualTo("clear");
  }

  private Principal reader() {
    return staff("compliance");
  }

  private Principal staff(String role) {
    return new Principal(
        actorId, AccountKind.PLATFORM_STAFF, null, false, false, null, List.of(), List.of(role));
  }

  private static OutletDraft draft() {
    return new OutletDraft(
        "Care",
        null,
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[]",
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        "ABCDE1234F",
        "DL",
        "FS",
        "TR",
        false,
        false,
        "Ada",
        "MM",
        null,
        false,
        false,
        false,
        false,
        "[]");
  }

  private static OutletDraft draftWithExtras() {
    return new OutletDraft(
        "Care",
        null,
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[]",
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        "ABCDE1234F",
        "DL",
        "FS",
        "TR",
        false,
        false,
        "Ada",
        "MM",
        null,
        false,
        false,
        false,
        false,
        "[{\"label\":\"a\",\"value\":\"b\"}]");
  }
}
