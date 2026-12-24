package in.medmate.pharmacy.application.support;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.domain.support.MessageRow;
import in.medmate.pharmacy.domain.support.SupportCase;
import in.medmate.pharmacy.domain.support.SupportFaq;
import in.medmate.pharmacy.domain.support.SupportMessage;
import in.medmate.pharmacy.domain.support.SupportRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.persistence.support.SupportFaqRepository;
import in.medmate.pharmacy.persistence.support.SupportMessageRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

// shortcut: live push is a later single-instance or published-event slice, add it when a screen
// cannot poll
@Service
public class SupportService {

  private final SupportFaqRepository faqs;
  private final SupportCaseRepository cases;
  private final SupportMessageRepository messages;
  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;
  private final HealthAccessLog access;
  private final StaffAudit audit;
  private final SupportEvents events;
  private final PharmacyNotice pharmacy;

  public SupportService(
      SupportFaqRepository faqs,
      SupportCaseRepository cases,
      SupportMessageRepository messages,
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      AppClock clock,
      HealthAccessLog access,
      StaffAudit audit,
      SupportEvents events,
      PharmacyNotice pharmacy) {
    this.faqs = faqs;
    this.cases = cases;
    this.messages = messages;
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.clock = clock;
    this.access = access;
    this.audit = audit;
    this.events = events;
    this.pharmacy = pharmacy;
  }

  public List<FaqView> faqs() {
    Principal principal = CurrentPrincipal.require();
    if (!SupportRules.readFaqs(principal)) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    List<SupportFaq> rows =
        StaffRight.SUPPORT_READ.allows(principal)
            ? faqs.findAllByOrderByPositionAscIdAsc()
            : faqs.findByPublishedTrueOrderByPositionAscIdAsc();
    return views(rows);
  }

  @Transactional
  public FaqView createFaq(Map<String, Object> body) {
    desk();
    SupportRules.FaqText text = check(() -> SupportRules.faq(body, false));
    Integer max = faqs.maxPosition();
    // shortcut: two creates can share a position, upgrade when FAQ order must be unique
    int position = (max == null ? 0 : max) + 1;
    SupportFaq saved =
        faqs.save(SupportFaq.create(text.question(), text.answer(), position, clock.instant()));
    audit.write(AuditEntry.of("faq.change", "faq", saved.getId()).change(Map.of(), fields(saved)));
    return view(saved);
  }

  @Transactional
  public FaqView updateFaq(UUID id, Map<String, Object> body) {
    desk();
    SupportRules.FaqText text = check(() -> SupportRules.faq(body, true));
    SupportFaq faq =
        faqs.lockById(id).orElseThrow(() -> ApiException.notFound(SupportRules.FAQ_MISSING));
    Map<String, Object> before = fields(faq);
    faq.revise(text.question(), text.answer(), text.published(), clock.instant());
    audit.write(AuditEntry.of("faq.change", "faq", id).change(before, fields(faq)));
    return view(faqs.save(faq));
  }

  private static Map<String, Object> fields(SupportFaq faq) {
    return Map.of(
        "question",
        faq.getQuestion(),
        "answer",
        faq.getAnswer(),
        "position",
        faq.getPosition(),
        "published",
        faq.isPublished());
  }

  @Transactional
  public List<FaqView> reorder(Map<String, Object> body) {
    desk();
    List<SupportFaq> rows = faqs.lockAll();
    List<UUID> ids =
        check(() -> SupportRules.order(body, rows.stream().map(SupportFaq::getId).toList()));
    Map<UUID, SupportFaq> byId = new HashMap<>();
    for (SupportFaq row : rows) {
      byId.put(row.getId(), row);
    }
    int position = 1;
    UUID bulk = UUID.randomUUID();
    for (UUID id : ids) {
      audit.write(
          AuditEntry.of("faq.change", "faq", id)
              .change("position", byId.get(id).getPosition(), position)
              .bulk(bulk));
      byId.get(id).place(position);
      position = position + 1;
    }
    faqs.saveAll(rows);
    return views(faqs.findAllByOrderByPositionAscIdAsc());
  }

  @Transactional
  public CaseDetail create(Map<String, Object> body) {
    Principal principal = CurrentPrincipal.require();
    if (!SupportRules.openCase(principal)) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    SupportRules.Draft draft = check(() -> SupportRules.open(body, principal.kind()));
    long number = cases.nextTicketNumber().longValue();
    UUID pharmacyId = SupportRules.approvedOwner(principal) ? principal.pharmacyId() : null;
    Instant now = clock.instant();
    SupportCase saved =
        cases.save(
            SupportCase.open(
                pharmacyId,
                principal.accountId(),
                draft.subject(),
                draft.category(),
                number,
                draft.orderId(),
                draft.billNumber(),
                now));
    if (draft.details() != null) {
      messages.save(
          SupportMessage.create(
              saved.getId(), principal.accountId(), draft.details(), now, null, null));
      events.messageCreated(saved.getId(), saved.getPharmacyId(), saved.getOpenedBy());
    }
    events.caseUpdated(saved.getId(), saved.getPharmacyId(), saved.getOpenedBy());
    return detail(saved);
  }

  public CasePage list(String pageRaw, String sizeRaw, String statusRaw) {
    Principal principal = listed();
    SupportRules.Page page = check(() -> SupportRules.page(pageRaw, sizeRaw));
    String status = check(() -> SupportRules.filterStatus(statusRaw));
    PageRequest request = PageRequest.of(page.page() - 1, page.size());
    Page<SupportCase> found =
        status == null ? all(principal, request) : byStatus(principal, status, request);
    return new CasePage(
        summaries(found.getContent()), page.page(), page.size(), found.getTotalElements());
  }

  private Page<SupportCase> all(Principal principal, PageRequest request) {
    if (StaffRight.SUPPORT_READ.allows(principal)) {
      return cases.findAllByOrderByCreatedAtDescIdDesc(request);
    }
    if (SupportRules.approvedOwner(principal)) {
      return cases.findByPharmacyIdOrderByCreatedAtDescIdDesc(principal.pharmacyId(), request);
    }
    return cases.findByOpenedByAndPharmacyIdIsNullOrderByCreatedAtDescIdDesc(
        principal.accountId(), request);
  }

  /** The same three scopes as without a status. A waiting chat is served oldest first. */
  private Page<SupportCase> byStatus(Principal principal, String status, PageRequest request) {
    Sort sort = Sort.by("createdAt", "id");
    PageRequest sorted = request.withSort("waiting".equals(status) ? sort : sort.descending());
    if (StaffRight.SUPPORT_READ.allows(principal)) {
      return cases.findByStatus(status, sorted);
    }
    if (SupportRules.approvedOwner(principal)) {
      return cases.findByPharmacyIdAndStatus(principal.pharmacyId(), status, sorted);
    }
    return cases.findByOpenedByAndPharmacyIdIsNullAndStatus(principal.accountId(), status, sorted);
  }

  public CaseDetail get(UUID id) {
    Principal principal = listed();
    SupportCase found =
        cases.findById(id).orElseThrow(() -> ApiException.notFound(SupportRules.MISSING));
    if (!SupportRules.readCase(principal, found.getPharmacyId(), found.getOpenedBy())) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    return detail(found);
  }

  @Transactional
  public MessageView reply(UUID id, Map<String, Object> body) {
    Principal principal = listed();
    String text = check(() -> SupportRules.caption(body, false));
    return addMessage(principal, id, text, null, null);
  }

  @Transactional
  public MessageView reply(UUID id, String text, MultipartFile image) {
    Principal principal = listed();
    // Content-Type is not read; the bytes are sniffed.
    byte[] bytes = photo(image);
    String type = bytes == null ? null : check(() -> SupportRules.imageType(bytes));
    String caption = check(() -> SupportRules.captionText(text, bytes != null));
    return addMessage(principal, id, caption, type, bytes);
  }

  @Transactional
  public CaseDetail claim(UUID id) {
    Principal principal = desk();
    // Before the case, as when an access ends. Otherwise a case could stay with somebody who left.
    if (!accounts.lockById(principal.accountId()).orElseThrow().mayAct(clock.instant())) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    SupportCase found = locked(id);
    check(
        () -> {
          SupportRules.claimStatus(found.getStatus());
          return Boolean.TRUE;
        });
    AuditEntry entry =
        AuditEntry.of("case.take", "case", id)
            .change("assigneeId", found.getAssigneeId(), principal.accountId());
    String before = found.getStatus();
    found.claim(principal.accountId());
    audit.write(entry.change("status", before, found.getStatus()));
    SupportCase saved = cases.save(found);
    events.caseUpdated(saved.getId(), saved.getPharmacyId(), saved.getOpenedBy());
    return detail(saved);
  }

  @Transactional
  public CaseDetail resolve(UUID id) {
    Principal principal = listed();
    SupportCase found = locked(id);
    if (!SupportRules.reply(principal, found.getPharmacyId(), found.getOpenedBy())) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    check(
        () -> {
          SupportRules.writable(found.getStatus());
          return Boolean.TRUE;
        });
    String before = found.getStatus();
    found.resolve(principal.accountId(), clock.instant());
    audit.write(
        AuditEntry.of("case.resolve", "case", id).change("status", before, found.getStatus()));
    SupportCase saved = cases.save(found);
    events.caseUpdated(saved.getId(), saved.getPharmacyId(), saved.getOpenedBy());
    if (StaffRight.SUPPORT_READ.allows(principal)) {
      pharmacy.supportResolved(saved.getPharmacyId(), saved.getId(), saved.getSubject());
    }
    return detail(saved);
  }

  public ImageFile image(UUID messageId) {
    access.guard(HealthAccess.SUPPORT_PHOTO, null, messageId.toString(), null, () -> listed());
    SupportMessage message =
        messages
            .findById(messageId)
            .orElseThrow(() -> ApiException.notFound(SupportRules.PHOTO_MISSING));
    SupportCase found =
        cases
            .findById(message.getCaseId())
            .orElseThrow(() -> ApiException.notFound(SupportRules.PHOTO_MISSING));
    if (!SupportRules.readCase(
        CurrentPrincipal.require(), found.getPharmacyId(), found.getOpenedBy())) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    if (message.getImageBytes() == null || message.getImageType() == null) {
      throw ApiException.notFound(SupportRules.PHOTO_MISSING);
    }
    access.viewed(
        HealthAccess.SUPPORT_PHOTO,
        found.getOpenedBy(),
        messageId.toString(),
        "case " + found.getId(),
        null);
    return new ImageFile(message.getImageBytes(), message.getImageType());
  }

  private MessageView addMessage(
      Principal principal, UUID id, String text, String type, byte[] bytes) {
    SupportCase found = locked(id);
    if (!SupportRules.reply(principal, found.getPharmacyId(), found.getOpenedBy())) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    check(
        () -> {
          SupportRules.writable(found.getStatus());
          return Boolean.TRUE;
        });
    SupportMessage saved =
        messages.save(
            SupportMessage.create(
                found.getId(), principal.accountId(), text, clock.instant(), type, bytes));
    // The text can hold health details, so only the case is named.
    audit.write(AuditEntry.of("case.reply", "case", id));
    events.messageCreated(found.getId(), found.getPharmacyId(), found.getOpenedBy());
    if (StaffRight.SUPPORT_READ.allows(principal)) {
      pharmacy.supportReply(
          found.getPharmacyId(), found.getId(), saved.getId(), found.getSubject());
    }
    return messageView(saved, accountNames(List.of(saved.getAuthorId())));
  }

  private SupportCase locked(UUID id) {
    return cases.lockById(id).orElseThrow(() -> ApiException.notFound(SupportRules.MISSING));
  }

  private CaseDetail detail(SupportCase found) {
    return toDetail(found, messages.findTexts(found.getId()));
  }

  private Principal desk() {
    Principal principal = CurrentPrincipal.require();
    if (!StaffRight.SUPPORT_ACT.allows(principal)) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    return principal;
  }

  private Principal listed() {
    Principal principal = CurrentPrincipal.require();
    if (!SupportRules.listCases(principal)) {
      throw ApiException.forbidden(SupportRules.FORBIDDEN);
    }
    return principal;
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (SupportRules.Invalid invalid) {
      throw invalid.conflict()
          ? ApiException.conflict(invalid.getMessage())
          : ApiException.badRequest(invalid.getMessage());
    }
  }

  private static byte[] photo(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    long size = file.getSize();
    if (size > SupportRules.PHOTO_MAX) {
      throw ApiException.badRequest(SupportRules.PHOTO_LARGE);
    }
    try {
      byte[] body = size < 0 ? limited(file.getInputStream()) : file.getBytes();
      if (body.length > SupportRules.PHOTO_MAX) {
        throw ApiException.badRequest(SupportRules.PHOTO_LARGE);
      }
      if (body.length == 0) {
        return null;
      }
      return body;
    } catch (IOException exception) {
      ApiException failure = ApiException.badRequest("Upload could not be read.");
      failure.initCause(exception);
      throw failure;
    }
  }

  private static byte[] limited(InputStream in) throws IOException {
    byte[] buf = new byte[SupportRules.PHOTO_MAX + 1];
    int read = 0;
    while (read < buf.length) {
      int n = in.read(buf, read, buf.length - read);
      if (n < 0) {
        break;
      }
      if (n == 0) {
        throw new IOException("empty read");
      }
      read += n;
    }
    if (read > SupportRules.PHOTO_MAX) {
      throw ApiException.badRequest(SupportRules.PHOTO_LARGE);
    }
    return java.util.Arrays.copyOf(buf, read);
  }

  private List<CaseSummary> summaries(List<SupportCase> rows) {
    Set<UUID> people = new LinkedHashSet<>();
    Set<UUID> shops = new LinkedHashSet<>();
    for (SupportCase row : rows) {
      people.add(row.getOpenedBy());
      people.add(row.getAssigneeId());
      shops.add(row.getPharmacyId());
    }
    Map<UUID, String> names = accountNames(people);
    Map<UUID, String> shopNames = pharmacyNames(shops);
    List<CaseSummary> summaries = new ArrayList<>();
    for (SupportCase row : rows) {
      summaries.add(summary(row, names, shopNames));
    }
    return summaries;
  }

  private CaseDetail toDetail(SupportCase found, List<MessageRow> rows) {
    Set<UUID> people = new LinkedHashSet<>();
    people.add(found.getOpenedBy());
    people.add(found.getAssigneeId());
    for (MessageRow row : rows) {
      people.add(row.authorId());
    }
    Map<UUID, String> names = accountNames(people);
    Map<UUID, String> shopNames =
        found.getPharmacyId() == null ? Map.of() : pharmacyNames(List.of(found.getPharmacyId()));
    List<MessageView> messages = new ArrayList<>();
    for (MessageRow row : rows) {
      messages.add(
          new MessageView(
              row.id(),
              row.authorId(),
              names.getOrDefault(row.authorId(), ""),
              row.body(),
              row.createdAt(),
              row.imageType() != null,
              imageUrl(row.id(), row.imageType() != null)));
    }
    CaseSummary summary = summary(found, names, shopNames);
    return new CaseDetail(
        summary.id(),
        summary.ticketNumber(),
        summary.pharmacyId(),
        summary.pharmacyName(),
        summary.openedByName(),
        summary.subject(),
        summary.category(),
        summary.status(),
        summary.assigneeId(),
        summary.assigneeName(),
        summary.createdAt(),
        summary.resolvedAt(),
        summary.orderId(),
        summary.billNumber(),
        messages);
  }

  private CaseSummary summary(
      SupportCase found, Map<UUID, String> names, Map<UUID, String> shopNames) {
    return new CaseSummary(
        found.getId(),
        SupportRules.ticket(found.getTicketNumber()),
        found.getPharmacyId(),
        found.getPharmacyId() == null ? "" : shopNames.getOrDefault(found.getPharmacyId(), ""),
        names.getOrDefault(found.getOpenedBy(), ""),
        found.getSubject(),
        found.getCategory(),
        found.getStatus(),
        found.getAssigneeId(),
        found.getAssigneeId() == null ? null : names.getOrDefault(found.getAssigneeId(), ""),
        found.getCreatedAt(),
        found.getResolvedAt(),
        found.getOrderRef(),
        found.getBillNumber());
  }

  private MessageView messageView(SupportMessage message, Map<UUID, String> names) {
    return new MessageView(
        message.getId(),
        message.getAuthorId(),
        names.getOrDefault(message.getAuthorId(), ""),
        message.getBody(),
        message.getCreatedAt(),
        message.getImageType() != null,
        imageUrl(message.getId(), message.getImageType() != null));
  }

  private Map<UUID, String> accountNames(Collection<UUID> ids) {
    Set<UUID> present = new LinkedHashSet<>();
    for (UUID id : ids) {
      if (id != null) {
        present.add(id);
      }
    }
    if (present.isEmpty()) {
      return Map.of();
    }
    Map<UUID, String> names = new HashMap<>();
    for (Account account : accounts.findAllById(present)) {
      String display = account.getDisplayName();
      names.put(account.getId(), display == null ? "" : display);
    }
    return names;
  }

  private Map<UUID, String> pharmacyNames(Collection<UUID> ids) {
    Set<UUID> present = new LinkedHashSet<>();
    for (UUID id : ids) {
      if (id != null) {
        present.add(id);
      }
    }
    if (present.isEmpty()) {
      return Map.of();
    }
    Map<UUID, String> names = new HashMap<>();
    for (Pharmacy pharmacy : pharmacies.findAllById(present)) {
      String name = pharmacy.getName();
      names.put(pharmacy.getId(), name == null ? "" : name);
    }
    return names;
  }

  private static List<FaqView> views(List<SupportFaq> rows) {
    List<FaqView> views = new ArrayList<>();
    for (SupportFaq row : rows) {
      views.add(view(row));
    }
    return views;
  }

  private static FaqView view(SupportFaq faq) {
    return new FaqView(
        faq.getId(), faq.getQuestion(), faq.getAnswer(), faq.getPosition(), faq.isPublished());
  }

  public record FaqView(UUID id, String question, String answer, int position, boolean published) {}

  public record MessageView(
      UUID id,
      UUID authorId,
      String authorName,
      String body,
      Instant createdAt,
      boolean hasImage,
      String imageUrl) {}

  private static String imageUrl(UUID messageId, boolean hasImage) {
    if (!hasImage) {
      return null;
    }
    return "/api/v1/support/messages/" + messageId + "/image";
  }

  public record CaseSummary(
      UUID id,
      String ticketNumber,
      UUID pharmacyId,
      String pharmacyName,
      String openedByName,
      String subject,
      String category,
      String status,
      UUID assigneeId,
      String assigneeName,
      Instant createdAt,
      Instant resolvedAt,
      String orderId,
      String billNumber) {}

  public record CaseDetail(
      UUID id,
      String ticketNumber,
      UUID pharmacyId,
      String pharmacyName,
      String openedByName,
      String subject,
      String category,
      String status,
      UUID assigneeId,
      String assigneeName,
      Instant createdAt,
      Instant resolvedAt,
      String orderId,
      String billNumber,
      List<MessageView> messages) {}

  public record CasePage(List<CaseSummary> cases, int page, int size, long total) {}

  public record ImageFile(byte[] body, String contentType) {}
}
