package in.medmate.pharmacy.application.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.support.SupportService.CaseDetail;
import in.medmate.pharmacy.application.support.SupportService.CasePage;
import in.medmate.pharmacy.application.support.SupportService.FaqView;
import in.medmate.pharmacy.application.support.SupportService.ImageFile;
import in.medmate.pharmacy.application.support.SupportService.MessageView;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.support.MessageRow;
import in.medmate.pharmacy.domain.support.SupportCase;
import in.medmate.pharmacy.domain.support.SupportFaq;
import in.medmate.pharmacy.domain.support.SupportMessage;
import in.medmate.pharmacy.domain.support.SupportRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.persistence.support.SupportFaqRepository;
import in.medmate.pharmacy.persistence.support.SupportMessageRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

class SupportServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);
  private final HealthAccessRepository views = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(views, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");

  private final SupportFaqRepository faqs = mock(SupportFaqRepository.class);
  private final SupportCaseRepository cases = mock(SupportCaseRepository.class);
  private final SupportMessageRepository messages = mock(SupportMessageRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final SupportEvents events = mock(SupportEvents.class);
  private final PharmacyNotice pharmacy = mock(PharmacyNotice.class);
  private final SupportService service =
      new SupportService(
          faqs,
          cases,
          messages,
          accounts,
          pharmacies,
          new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
          access,
          audit,
          events,
          pharmacy);

  private UUID accountId;

  @BeforeEach
  void setUp() {
    accountId = UUID.randomUUID();
    when(faqs.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(cases.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(messages.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(messages.findTexts(any())).thenReturn(List.of());
    when(accounts.findAllById(any())).thenReturn(List.of());
    when(pharmacies.findAllById(any())).thenReturn(List.of());
    CurrentPrincipal.clear();
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void faqsFollowTheReaderAndANewRowUsesTheNextPosition() throws Exception {
    assertThatThrownBy(service::faqs).isInstanceOf(ApiException.class);
    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    assertStatus(() -> service.faqs(), HttpStatus.FORBIDDEN);
    signIn(AccountKind.PHARMACY_OWNER, UUID.randomUUID(), "approved", List.of(), List.of());
    when(faqs.findByPublishedTrueOrderByPositionAscIdAsc()).thenReturn(List.of());
    assertThat(service.faqs()).isEmpty();
    SupportFaq published = SupportFaq.create("Q", "A", 2, NOW);
    when(faqs.findByPublishedTrueOrderByPositionAscIdAsc()).thenReturn(List.of(published));
    assertThat(service.faqs()).extracting(FaqView::published).containsExactly(true);

    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    when(faqs.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(published));
    assertThat(service.faqs()).hasSize(1);
    when(faqs.maxPosition()).thenReturn(null);
    FaqView first = service.createFaq(Map.of("question", "How?", "answer", "Slowly."));
    assertThat(first.position()).isEqualTo(1);
    assertThat(first.published()).isTrue();
    when(faqs.maxPosition()).thenReturn(4);
    assertThat(service.createFaq(Map.of("question", "Next?", "answer", "Yes.")).position())
        .isEqualTo(5);
    signIn(AccountKind.PHARMACY_OWNER, UUID.randomUUID(), "approved", List.of(), List.of());
    assertStatus(
        () -> service.createFaq(Map.of("question", "Q", "answer", "A")), HttpStatus.FORBIDDEN);
    verify(faqs, never()).lockById(any());

    signIn(AccountKind.PLATFORM_STAFF, null, null, List.of("support"), List.of());
    SupportFaq existing = SupportFaq.create("Old", "Answer", 3, NOW);
    when(faqs.lockById(existing.getId())).thenReturn(Optional.of(existing));
    FaqView hidden =
        service.updateFaq(
            existing.getId(), Map.of("question", "Old", "answer", "Answer", "published", false));
    assertThat(hidden.published()).isFalse();
    assertThat(hidden.position()).isEqualTo(3);
    assertStatus(
        () -> service.updateFaq(existing.getId(), Map.of("question", "Old", "answer", "Answer")),
        HttpStatus.BAD_REQUEST);
    when(faqs.lockById(existing.getId())).thenReturn(Optional.empty());
    assertStatus(
        () ->
            service.updateFaq(
                existing.getId(), Map.of("question", "Old", "answer", "Answer", "published", true)),
        HttpStatus.NOT_FOUND);

    SupportFaq second = SupportFaq.create("Two", "B", 8, NOW);
    when(faqs.lockAll()).thenReturn(List.of(existing, second));
    when(faqs.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(second, existing));
    List<FaqView> ordered =
        service.reorder(
            Map.of("ids", List.of(second.getId().toString(), existing.getId().toString())));
    assertThat(ordered).extracting(FaqView::id).containsExactly(second.getId(), existing.getId());
    assertThat(second.getPosition()).isEqualTo(1);
    assertThat(existing.getPosition()).isEqualTo(2);
    when(faqs.lockAll()).thenReturn(List.of());
    when(faqs.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of());
    assertThat(service.reorder(Map.of("ids", List.of()))).isEmpty();
    assertStatus(() -> service.reorder(Map.of("ids", List.of("nope"))), HttpStatus.BAD_REQUEST);

    for (Class<?> type : List.of(SupportFaq.class, SupportCase.class, SupportMessage.class)) {
      Constructor<?> empty = type.getDeclaredConstructor();
      empty.setAccessible(true);
      empty.newInstance();
    }
  }

  @Test
  void createStoresAPharmacyTicketAndAPersonalChat() {
    UUID pharmacyId = UUID.randomUUID();
    signIn(AccountKind.PHARMACY_OWNER, pharmacyId, "approved", List.of(), List.of());
    when(cases.nextTicketNumber()).thenReturn(7L);
    Account ada = new Account(accountId, "+919800000001", "pharmacy", "Ada", NOW);
    Pharmacy shop = mock(Pharmacy.class);
    when(shop.getId()).thenReturn(pharmacyId);
    when(shop.getName()).thenReturn("Sri Sai Medicals");
    when(accounts.findAllById(any())).thenReturn(List.of(ada));
    when(pharmacies.findAllById(any())).thenReturn(List.of(shop));
    when(messages.findTexts(any()))
        .thenReturn(List.of(new MessageRow(UUID.randomUUID(), accountId, "One line.", NOW, null)));
    CaseDetail ticket =
        service.create(
            Map.of(
                "kind", "ticket",
                "subject", "GST rate",
                "category", "Billing",
                "details", "One line.",
                "orderId", "ORD-1",
                "billNumber", "BILL-9"));
    assertThat(ticket.ticketNumber()).isEqualTo("TKT-7");
    assertThat(ticket.pharmacyId()).isEqualTo(pharmacyId);
    assertThat(ticket.pharmacyName()).isEqualTo("Sri Sai Medicals");
    assertThat(ticket.openedByName()).isEqualTo("Ada");
    assertThat(ticket.status()).isEqualTo("waiting");
    assertThat(ticket.assigneeId()).isNull();
    assertThat(ticket.assigneeName()).isNull();
    assertThat(ticket.orderId()).isEqualTo("ORD-1");
    assertThat(ticket.billNumber()).isEqualTo("BILL-9");
    assertThat(ticket.messages()).hasSize(1);
    assertThat(ticket.messages().getFirst().hasImage()).isFalse();
    ArgumentCaptor<SupportMessage> stored = ArgumentCaptor.forClass(SupportMessage.class);
    verify(messages).save(stored.capture());
    assertThat(stored.getValue().getBody()).isEqualTo("One line.");
    assertThat(stored.getValue().getImageBytes()).isNull();

    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    when(cases.nextTicketNumber()).thenReturn(BigInteger.valueOf(8));
    when(messages.findTexts(any())).thenReturn(List.of());
    when(accounts.findAllById(any()))
        .thenReturn(List.of(new Account(accountId, "+919800000002", "customer", null, NOW)));
    CaseDetail chat =
        service.create(Map.of("kind", "chat", "subject", "Need a person", "category", "Nope"));
    assertThat(chat.pharmacyId()).isNull();
    assertThat(chat.pharmacyName()).isEmpty();
    assertThat(chat.category()).isEqualTo("Live chat");
    assertThat(chat.openedByName()).isEmpty();
    assertThat(chat.messages()).isEmpty();
    assertThat(chat.ticketNumber()).isEqualTo("TKT-8");

    signIn(
        AccountKind.PHARMACY_STAFF,
        pharmacyId,
        "approved",
        List.of(),
        List.of("support:read", "support:write"));
    assertStatus(
        () -> service.create(Map.of("kind", "ticket", "subject", "S", "category", "Billing")),
        HttpStatus.FORBIDDEN);
    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    assertStatus(
        () -> service.create(Map.of("kind", "ticket", "subject", "S", "category", "Inventory")),
        HttpStatus.BAD_REQUEST);
  }

  @Test
  void aStatusFilterKeepsTheScopeOfTheCallerAndWaitingIsOldestFirst() {
    PageImpl<SupportCase> none = new PageImpl<>(List.of(), PageRequest.of(0, 25), 0);
    Sort oldest = Sort.by("createdAt", "id");
    ArgumentCaptor<Pageable> asked = ArgumentCaptor.forClass(Pageable.class);

    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    when(cases.findByStatus(any(), any())).thenReturn(none);
    service.list(null, null, "waiting");
    verify(cases).findByStatus(eq("waiting"), asked.capture());
    assertThat(asked.getValue().getSort()).isEqualTo(oldest);
    assertStatus(() -> service.list(null, null, "closed"), HttpStatus.BAD_REQUEST);

    UUID shop = UUID.randomUUID();
    signIn(AccountKind.PHARMACY_OWNER, shop, "approved", List.of(), List.of());
    when(cases.findByPharmacyIdAndStatus(any(), any(), any())).thenReturn(none);
    service.list(null, null, "open");
    verify(cases).findByPharmacyIdAndStatus(eq(shop), eq("open"), asked.capture());
    assertThat(asked.getValue().getSort()).isEqualTo(oldest.descending());

    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    when(cases.findByOpenedByAndPharmacyIdIsNullAndStatus(any(), any(), any())).thenReturn(none);
    service.list(null, null, "resolved");
    verify(cases).findByOpenedByAndPharmacyIdIsNullAndStatus(eq(accountId), eq("resolved"), any());
  }

  @Test
  void listAndGetHideMissingIdsFromPeopleWhoCannotList() {
    signIn(
        AccountKind.PHARMACY_STAFF,
        UUID.randomUUID(),
        "approved",
        List.of(),
        List.of("support:write"));
    assertStatus(() -> service.list("1", "25", null), HttpStatus.FORBIDDEN);
    assertStatus(() -> service.get(UUID.randomUUID()), HttpStatus.FORBIDDEN);
    verify(cases, never()).findById(any());

    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    when(cases.findAllByOrderByCreatedAtDescIdDesc(any()))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));
    CasePage empty = service.list(null, null, null);
    assertThat(empty.cases()).isEmpty();
    assertThat(empty.total()).isZero();
    assertStatus(() -> service.list("0", "10", null), HttpStatus.BAD_REQUEST);
    UUID missing = UUID.randomUUID();
    when(cases.findById(missing)).thenReturn(Optional.empty());
    assertStatus(() -> service.get(missing), HttpStatus.NOT_FOUND);

    UUID shopA = UUID.randomUUID();
    UUID shopB = UUID.randomUUID();
    UUID shopC = UUID.randomUUID();
    UUID assignee = UUID.randomUUID();
    UUID named = UUID.randomUUID();
    UUID blank = UUID.randomUUID();
    SupportCase pharmacyCase =
        SupportCase.open(shopA, named, "GST", "Billing", 1, "ORD-1", null, NOW);
    pharmacyCase.claim(assignee);
    SupportCase unnamedShop = SupportCase.open(shopB, blank, "Name", "Other", 2, null, null, NOW);
    SupportCase missingShop = SupportCase.open(shopC, named, "Gone", "Other", 3, null, "B-1", NOW);
    SupportCase personal = SupportCase.open(null, accountId, "Rider", "Payout", 4, null, null, NOW);
    Account ada = new Account(named, "+919800000003", "pharmacy", "Ada", NOW);
    Account noname = new Account(blank, "+919800000004", "customer", null, NOW);
    Pharmacy namedShop = mock(Pharmacy.class);
    when(namedShop.getId()).thenReturn(shopA);
    when(namedShop.getName()).thenReturn("Sri Sai Medicals");
    Pharmacy blankShop = mock(Pharmacy.class);
    when(blankShop.getId()).thenReturn(shopB);
    when(blankShop.getName()).thenReturn(null);
    when(accounts.findAllById(any())).thenReturn(List.of(ada, noname));
    when(pharmacies.findAllById(any())).thenReturn(List.of(namedShop, blankShop));
    when(cases.findAllByOrderByCreatedAtDescIdDesc(any()))
        .thenReturn(
            new PageImpl<>(
                List.of(pharmacyCase, unnamedShop, missingShop, personal),
                PageRequest.of(1, 10),
                40));
    CasePage page = service.list("2", "10", null);
    assertThat(page.page()).isEqualTo(2);
    assertThat(page.size()).isEqualTo(10);
    assertThat(page.total()).isEqualTo(40);
    assertThat(page.cases().getFirst().pharmacyName()).isEqualTo("Sri Sai Medicals");
    assertThat(page.cases().getFirst().openedByName()).isEqualTo("Ada");
    assertThat(page.cases().getFirst().assigneeName()).isEmpty();
    assertThat(page.cases().get(1).pharmacyName()).isEmpty();
    assertThat(page.cases().get(2).pharmacyName()).isEmpty();
    assertThat(page.cases().get(3).pharmacyId()).isNull();
    assertThat(page.cases().get(3).openedByName()).isEmpty();
    assertThat(page.cases().get(3).assigneeName()).isNull();
    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(cases, times(2)).findAllByOrderByCreatedAtDescIdDesc(pageable.capture());
    assertThat(pageable.getAllValues().get(1).getPageNumber()).isEqualTo(1);

    signIn(AccountKind.PHARMACY_OWNER, shopA, "approved", List.of(), List.of());
    when(cases.findByPharmacyIdOrderByCreatedAtDescIdDesc(any(), any()))
        .thenReturn(new PageImpl<>(List.of(pharmacyCase), PageRequest.of(0, 25), 1));
    assertThat(service.list("1", "25", null).cases()).hasSize(1);
    when(cases.findById(personal.getId())).thenReturn(Optional.of(personal));
    assertStatus(() -> service.get(personal.getId()), HttpStatus.FORBIDDEN);
    when(cases.findById(pharmacyCase.getId())).thenReturn(Optional.of(pharmacyCase));
    when(messages.findTexts(pharmacyCase.getId()))
        .thenReturn(
            List.of(
                new MessageRow(UUID.randomUUID(), named, "text", NOW, null),
                new MessageRow(UUID.randomUUID(), named, "", NOW, "image/png")));
    CaseDetail detail = service.get(pharmacyCase.getId());
    assertThat(detail.messages()).extracting(MessageView::hasImage).containsExactly(false, true);

    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    when(cases.findByOpenedByAndPharmacyIdIsNullOrderByCreatedAtDescIdDesc(any(), any()))
        .thenReturn(new PageImpl<>(List.of(personal), PageRequest.of(0, 25), 1));
    assertThat(service.list("1", "25", null).cases().getFirst().pharmacyName()).isEmpty();
    when(cases.findById(personal.getId())).thenReturn(Optional.of(personal));
    when(messages.findTexts(personal.getId())).thenReturn(List.of());
    assertThat(service.get(personal.getId()).pharmacyId()).isNull();
  }

  @Test
  void claimReplyAndResolveStopAtTheStatusAndTheAudience() throws Exception {
    UUID pharmacyId = UUID.randomUUID();
    SupportCase waiting =
        SupportCase.open(pharmacyId, UUID.randomUUID(), "GST", "Billing", 3, null, null, NOW);
    signIn(AccountKind.PLATFORM_STAFF, null, null, List.of("compliance"), List.of());
    when(cases.lockById(waiting.getId())).thenReturn(Optional.of(waiting));
    assertStatus(() -> service.claim(waiting.getId()), HttpStatus.FORBIDDEN);
    assertStatus(() -> service.resolve(waiting.getId()), HttpStatus.FORBIDDEN);
    assertStatus(() -> service.reply(waiting.getId(), Map.of("text", "Hi")), HttpStatus.FORBIDDEN);
    verify(cases, never()).save(any());
    verify(messages, never()).save(any());

    // 00 D3: an admin can work on a case.
    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    Account admin = new Account(accountId, "+919800000005", "admin", "Nia", NOW);
    when(accounts.lockById(any())).thenReturn(Optional.of(admin));
    // 01 AC-7: the access ended while this request was on its way.
    admin.setDisabled(true);
    assertStatus(() -> service.claim(waiting.getId()), HttpStatus.FORBIDDEN);
    admin.enable();
    when(cases.lockById(any())).thenReturn(Optional.empty());
    assertStatus(() -> service.claim(UUID.randomUUID()), HttpStatus.NOT_FOUND);
    when(cases.lockById(waiting.getId())).thenReturn(Optional.of(waiting));
    when(accounts.findAllById(any()))
        .thenReturn(List.of(new Account(accountId, "+919800000005", "staff", "Nia", NOW)));
    CaseDetail claimed = service.claim(waiting.getId());
    assertThat(claimed.status()).isEqualTo("open");
    assertThat(claimed.assigneeId()).isEqualTo(accountId);
    assertThat(claimed.assigneeName()).isEqualTo("Nia");
    assertStatus(() -> service.claim(waiting.getId()), HttpStatus.CONFLICT);

    byte[] jpeg = new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    MultipartFile photo = mock(MultipartFile.class);
    when(photo.isEmpty()).thenReturn(false);
    when(photo.getSize()).thenReturn((long) jpeg.length);
    when(photo.getBytes()).thenReturn(jpeg);
    when(photo.getContentType()).thenReturn("image/gif");
    MessageView sent = service.reply(waiting.getId(), "  See this.  ", photo);
    assertThat(sent.hasImage()).isTrue();
    assertThat(sent.imageUrl()).isEqualTo("/api/v1/support/messages/" + sent.id() + "/image");
    assertThat(sent.body()).isEqualTo("See this.");
    assertThat(sent.authorName()).isEqualTo("Nia");
    verify(photo, never()).getContentType();
    ArgumentCaptor<SupportMessage> stored = ArgumentCaptor.forClass(SupportMessage.class);
    verify(messages).save(stored.capture());
    assertThat(stored.getValue().getImageType()).isEqualTo("image/jpeg");
    assertThat(stored.getValue().getImageBytes()).containsExactly(jpeg[0], jpeg[1], jpeg[2]);

    MessageView text = service.reply(waiting.getId(), Map.of("text", "Plain"));
    assertThat(text.hasImage()).isFalse();
    assertThat(text.imageUrl()).isNull();
    assertThat(text.body()).isEqualTo("Plain");
    verify(pharmacy).supportReply(pharmacyId, waiting.getId(), text.id(), "GST");

    SupportCase deskCase =
        SupportCase.open(pharmacyId, UUID.randomUUID(), "GST", "Billing", 3, null, null, NOW);
    when(cases.lockById(deskCase.getId())).thenReturn(Optional.of(deskCase));
    CaseDetail deskResolved = service.resolve(deskCase.getId());
    assertThat(deskResolved.status()).isEqualTo("resolved");
    verify(pharmacy).supportResolved(pharmacyId, deskCase.getId(), "GST");

    when(cases.lockById(waiting.getId())).thenReturn(Optional.of(waiting));
    signIn(AccountKind.PHARMACY_OWNER, pharmacyId, "approved", List.of(), List.of());
    CaseDetail resolved = service.resolve(waiting.getId());
    assertThat(resolved.status()).isEqualTo("resolved");
    assertThat(resolved.resolvedAt()).isEqualTo(NOW);
    assertThat(resolved.assigneeId()).isEqualTo(accountId);
    assertStatus(() -> service.resolve(waiting.getId()), HttpStatus.CONFLICT);
    assertStatus(
        () -> service.reply(waiting.getId(), Map.of("text", "Again")), HttpStatus.CONFLICT);
    verify(messages, org.mockito.Mockito.times(2)).save(any());

    signIn(AccountKind.PHARMACY_STAFF, pharmacyId, "approved", List.of(), List.of("support:read"));
    assertStatus(() -> service.claim(waiting.getId()), HttpStatus.FORBIDDEN);
    MultipartFile ignored = mock(MultipartFile.class);
    assertStatus(() -> service.reply(waiting.getId(), "Hi", ignored), HttpStatus.FORBIDDEN);
    verify(ignored, never()).getSize();

    for (Class<?> type : List.of(SupportFaq.class, SupportCase.class, SupportMessage.class)) {
      Constructor<?> empty = type.getDeclaredConstructor();
      empty.setAccessible(true);
      assertThat(empty.newInstance()).isNotNull();
    }
  }

  @Test
  void photosAreSniffedAndCappedBeforeTheyAreStored() throws Exception {
    UUID pharmacyId = UUID.randomUUID();
    SupportCase waiting =
        SupportCase.open(pharmacyId, accountId, "GST", "Billing", 1, null, null, NOW);
    signIn(AccountKind.PHARMACY_OWNER, pharmacyId, "approved", List.of(), List.of());
    when(cases.lockById(waiting.getId())).thenReturn(Optional.of(waiting));

    MultipartFile huge = mock(MultipartFile.class);
    when(huge.isEmpty()).thenReturn(false);
    when(huge.getSize()).thenReturn(SupportRules.PHOTO_MAX + 1L);
    assertStatus(() -> service.reply(waiting.getId(), "Hi", huge), HttpStatus.BAD_REQUEST);
    verify(huge, never()).getBytes();
    verify(cases, never()).lockById(any());

    MultipartFile lying = mock(MultipartFile.class);
    when(lying.isEmpty()).thenReturn(false);
    when(lying.getSize()).thenReturn(1L);
    when(lying.getBytes()).thenReturn(new byte[SupportRules.PHOTO_MAX + 1]);
    assertStatus(() -> service.reply(waiting.getId(), "Hi", lying), HttpStatus.BAD_REQUEST);

    MultipartFile gif = mock(MultipartFile.class);
    when(gif.isEmpty()).thenReturn(false);
    byte[] gifBytes = new byte[] {'G', 'I', 'F'};
    when(gif.getSize()).thenReturn((long) gifBytes.length);
    when(gif.getBytes()).thenReturn(gifBytes);
    when(gif.getContentType()).thenReturn("image/png");
    assertStatus(() -> service.reply(waiting.getId(), "Hi", gif), HttpStatus.BAD_REQUEST);
    verify(gif, never()).getContentType();

    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getSize()).thenReturn(4L);
    when(broken.getBytes()).thenThrow(new IOException("disk"));
    assertThatThrownBy(() -> service.reply(waiting.getId(), "Hi", broken))
        .isInstanceOf(ApiException.class)
        .hasMessage("Upload could not be read.")
        .cause()
        .isInstanceOf(IOException.class);

    MultipartFile unread = mock(MultipartFile.class);
    when(unread.isEmpty()).thenReturn(false);
    when(unread.getSize()).thenReturn(-1L);
    when(unread.getInputStream()).thenThrow(new IOException("closed"));
    assertThatThrownBy(() -> service.reply(waiting.getId(), "Hi", unread))
        .isInstanceOf(ApiException.class)
        .hasMessage("Upload could not be read.");

    MultipartFile stalled = mock(MultipartFile.class);
    when(stalled.isEmpty()).thenReturn(false);
    when(stalled.getSize()).thenReturn(-1L);
    when(stalled.getInputStream()).thenReturn(zero());
    assertThatThrownBy(() -> service.reply(waiting.getId(), "Hi", stalled))
        .isInstanceOf(ApiException.class)
        .hasMessage("Upload could not be read.")
        .cause()
        .hasMessage("empty read");

    MultipartFile overflow = mock(MultipartFile.class);
    when(overflow.isEmpty()).thenReturn(false);
    when(overflow.getSize()).thenReturn(-1L);
    when(overflow.getInputStream()).thenReturn(fill(SupportRules.PHOTO_MAX + 1));
    assertStatus(() -> service.reply(waiting.getId(), "Hi", overflow), HttpStatus.BAD_REQUEST);

    byte[] jpeg = new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    MultipartFile streamed = mock(MultipartFile.class);
    when(streamed.isEmpty()).thenReturn(false);
    when(streamed.getSize()).thenReturn(-1L);
    when(streamed.getInputStream()).thenReturn(new ByteArrayInputStream(jpeg));
    MessageView streamedView = service.reply(waiting.getId(), null, streamed);
    assertThat(streamedView.hasImage()).isTrue();
    assertThat(streamedView.body()).isEmpty();

    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(false);
    when(empty.getSize()).thenReturn(0L);
    when(empty.getBytes()).thenReturn(new byte[0]);
    MessageView plain = service.reply(waiting.getId(), "Noted", empty);
    assertThat(plain.hasImage()).isFalse();
    assertThat(service.reply(waiting.getId(), "Noted", null).hasImage()).isFalse();
    MultipartFile blank = mock(MultipartFile.class);
    when(blank.isEmpty()).thenReturn(true);
    assertThat(service.reply(waiting.getId(), "Noted", blank).body()).isEqualTo("Noted");
    verify(blank, never()).getSize();
  }

  @Test
  void imageRequiresTheCaseAudienceAndDoesNotInventBytes() {
    UUID pharmacyId = UUID.randomUUID();
    UUID messageId = UUID.randomUUID();
    signIn(
        AccountKind.PHARMACY_STAFF,
        pharmacyId,
        "approved",
        List.of(),
        List.of("support:read", "support:write"));
    assertStatus(() -> service.image(messageId), HttpStatus.FORBIDDEN);
    verify(messages, never()).findById(any());

    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    when(messages.findById(messageId)).thenReturn(Optional.empty());
    assertStatus(() -> service.image(messageId), HttpStatus.NOT_FOUND);

    SupportCase waiting =
        SupportCase.open(pharmacyId, UUID.randomUUID(), "GST", "Billing", 1, null, null, NOW);
    SupportMessage orphan =
        SupportMessage.create(UUID.randomUUID(), accountId, "", NOW, "image/png", new byte[] {1});
    when(messages.findById(orphan.getId())).thenReturn(Optional.of(orphan));
    when(cases.findById(orphan.getCaseId())).thenReturn(Optional.empty());
    assertStatus(() -> service.image(orphan.getId()), HttpStatus.NOT_FOUND);

    SupportMessage photo =
        SupportMessage.create(waiting.getId(), accountId, "", NOW, "image/png", new byte[] {1, 2});
    when(messages.findById(photo.getId())).thenReturn(Optional.of(photo));
    when(cases.findById(waiting.getId())).thenReturn(Optional.of(waiting));
    signIn(AccountKind.CUSTOMER, null, null, List.of(), List.of());
    assertStatus(() -> service.image(photo.getId()), HttpStatus.FORBIDDEN);

    signIn(AccountKind.ADMIN, null, null, List.of(), List.of());
    SupportMessage typeless =
        SupportMessage.create(waiting.getId(), accountId, "x", NOW, null, new byte[] {1});
    when(messages.findById(typeless.getId())).thenReturn(Optional.of(typeless));
    assertStatus(() -> service.image(typeless.getId()), HttpStatus.NOT_FOUND);
    SupportMessage byteless =
        SupportMessage.create(waiting.getId(), accountId, "x", NOW, "image/png", null);
    when(messages.findById(byteless.getId())).thenReturn(Optional.of(byteless));
    assertStatus(() -> service.image(byteless.getId()), HttpStatus.NOT_FOUND);

    ImageFile file = service.image(photo.getId());
    assertThat(file.contentType()).isEqualTo("image/png");
    assertThat(file.body()).containsExactly(1, 2);
  }

  private void signIn(
      AccountKind kind,
      UUID pharmacyId,
      String status,
      List<String> subtypes,
      List<String> permissions) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, false, false, status, permissions, subtypes));
  }

  private static void assertStatus(Runnable call, HttpStatus status) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .extracting(error -> ((ApiException) error).getStatus())
        .isEqualTo(status);
  }

  private static InputStream zero() {
    return new InputStream() {
      @Override
      public int read() {
        return 0;
      }

      @Override
      public int read(byte[] buffer, int offset, int length) {
        return 0;
      }
    };
  }

  private static InputStream fill(int count) {
    return new InputStream() {
      private int left = count;

      @Override
      public int read() {
        if (left == 0) {
          return -1;
        }
        left = left - 1;
        return 0;
      }

      @Override
      public int read(byte[] buffer, int offset, int length) {
        if (left == 0) {
          return -1;
        }
        int n = Math.min(length, left);
        left = left - n;
        return n;
      }
    };
  }
}
