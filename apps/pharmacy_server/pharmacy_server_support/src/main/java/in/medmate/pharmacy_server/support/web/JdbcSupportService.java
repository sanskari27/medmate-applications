package in.medmate.pharmacy_server.support.web;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.session.AccountDirectory;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import in.medmate.pharmacy_server.support.access.SupportAccess;
import in.medmate.pharmacy_server.support.access.SupportRules;
import in.medmate.pharmacy_server.support.store.SupportStore;
import in.medmate.pharmacy_server.support.stream.SupportHub;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Profile({"local", "prod", "identity-it"})
public class JdbcSupportService implements SupportService {

    private final SupportStore store;
    private final AccountDirectory directory;
    private final SupportHub hub;
    private final Clock clock;

    public JdbcSupportService(SupportStore store, AccountDirectory directory, SupportHub hub, Clock clock) {
        this.store = store;
        this.directory = directory;
        this.hub = hub;
        this.clock = clock;
    }

    @Override
    public List<SupportViews.FaqView> faqs(AccountPrincipal principal) {
        if (!SupportAccess.faqs(principal)) {
            throw forbidden();
        }
        boolean publishedOnly = !SupportAccess.editFaqs(principal);
        return store.faqs(publishedOnly).stream().map(JdbcSupportService::faq).toList();
    }

    @Override
    @Transactional
    public SupportViews.FaqView createFaq(AccountPrincipal principal, String question, String answer) {
        if (!SupportAccess.editFaqs(principal)) {
            throw forbidden();
        }
        SupportRules.FaqText text = SupportRules.faq(question, answer);
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        store.insertFaq(id, text.question(), text.answer(), store.nextFaqPosition(), now);
        return store.findFaq(id).map(JdbcSupportService::faq).orElseThrow(JdbcSupportService::missingFaq);
    }

    @Override
    @Transactional
    public SupportViews.FaqView updateFaq(
            AccountPrincipal principal, UUID id, String question, String answer, boolean published) {
        if (!SupportAccess.editFaqs(principal)) {
            throw forbidden();
        }
        if (store.findFaq(id).isEmpty()) {
            throw missingFaq();
        }
        SupportRules.FaqText text = SupportRules.faq(question, answer);
        store.updateFaq(id, text.question(), text.answer(), published, clock.instant());
        return store.findFaq(id).map(JdbcSupportService::faq).orElseThrow(JdbcSupportService::missingFaq);
    }

    @Override
    @Transactional
    public List<SupportViews.FaqView> reorder(AccountPrincipal principal, List<UUID> ids) {
        if (!SupportAccess.editFaqs(principal)) {
            throw forbidden();
        }
        List<UUID> existing = store.faqIds();
        if (ids == null || ids.size() != existing.size() || !new HashSet<>(ids).equals(new HashSet<>(existing))) {
            throw bad("FAQ order is incomplete.");
        }
        for (int index = 0; index < ids.size(); index++) {
            store.setFaqPosition(ids.get(index), index + 1);
        }
        return faqs(principal);
    }

    @Override
    @Transactional
    public SupportViews.CaseDetail createCase(
            AccountPrincipal principal, String kind, String subject, String category, String details) {
        if (!SupportAccess.createCase(principal)) {
            throw forbidden();
        }
        SupportRules.Opened opened = SupportRules.open(principal.accountType(), kind, subject, category, details);
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        UUID pharmacyId = principal.accountType() == AccountType.PHARMACY ? principal.pharmacyId() : null;
        store.insertCase(id, pharmacyId, principal.id(), opened.subject(), opened.category(), now);
        if (opened.firstMessage() != null) {
            store.insertMessage(UUID.randomUUID(), id, principal.id(), opened.firstMessage(), now);
        }
        SupportStore.CaseRow row = requireCase(id);
        SupportViews.CaseDetail detail = detail(row);
        afterCommit(() -> hub.caseUpdated(detail.id(), detail.pharmacyId(), row.openedBy()));
        return detail;
    }

    @Override
    public SupportViews.CaseList cases(AccountPrincipal principal, PageQuery page) {
        if (!SupportAccess.listCases(principal)) {
            throw forbidden();
        }
        if (SupportAccess.editFaqs(principal)) {
            return new SupportViews.CaseList(
                    summaries(store.cases(null, page.size(), page.offset())),
                    page.page(),
                    page.size(),
                    store.caseCount(null));
        }
        if (principal.accountType() == AccountType.PHARMACY) {
            return new SupportViews.CaseList(
                    summaries(store.cases(principal.pharmacyId(), page.size(), page.offset())),
                    page.page(),
                    page.size(),
                    store.caseCount(principal.pharmacyId()));
        }
        return new SupportViews.CaseList(
                summaries(store.casesOpenedBy(principal.id(), page.size(), page.offset())),
                page.page(),
                page.size(),
                store.caseCountOpenedBy(principal.id()));
    }

    @Override
    public SupportViews.CaseDetail caseDetail(AccountPrincipal principal, UUID id) {
        if (!SupportAccess.listCases(principal)) {
            throw forbidden();
        }
        SupportStore.CaseRow row = requireCase(id);
        if (!SupportAccess.readCase(principal, row.pharmacyId(), row.openedBy())) {
            throw forbidden();
        }
        return detail(row);
    }

    @Override
    @Transactional
    public SupportViews.MessageView message(
            AccountPrincipal principal, UUID id, String text, byte[] image, String contentType) {
        if (!SupportAccess.listCases(principal)) {
            throw forbidden();
        }
        SupportStore.CaseRow current = requireCase(id);
        if (!SupportAccess.reply(principal, current.pharmacyId(), current.openedBy())) {
            throw forbidden();
        }
        SupportRules.reply(phase(current));
        SupportRules.Photo photo = SupportRules.photo(contentType, image);
        String body = SupportRules.caption(text, photo != null);
        UUID messageId = UUID.randomUUID();
        Instant now = clock.instant();
        boolean saved = photo == null
                ? store.insertMessage(messageId, id, principal.id(), body, now)
                : store.insertPhoto(messageId, id, principal.id(), body, now, photo.type(), photo.body());
        if (!saved) {
            throw conflict("This chat is already resolved.");
        }
        String authorName = directory.displayNames(Set.of(principal.id())).getOrDefault(principal.id(), "");
        afterCommit(() -> {
            hub.messageCreated(id, current.pharmacyId(), current.openedBy());
            hub.caseUpdated(id, current.pharmacyId(), current.openedBy());
        });
        String imageUrl = photo == null ? null : SupportRules.dataUrl(photo.type(), photo.body());
        return new SupportViews.MessageView(messageId, principal.id(), authorName, body, now, imageUrl);
    }

    @Override
    @Transactional
    public SupportViews.CaseDetail claim(AccountPrincipal principal, UUID id) {
        if (!SupportAccess.claim(principal)) {
            throw forbidden();
        }
        SupportStore.CaseRow row = requireCase(id);
        SupportRules.claim(phase(row), principal.id());
        if (!store.claim(id, principal.id())) {
            throw conflict("This chat has already been picked up.");
        }
        SupportStore.CaseRow claimed = requireCase(id);
        SupportViews.CaseDetail detail = detail(claimed);
        afterCommit(() -> hub.caseUpdated(detail.id(), detail.pharmacyId(), claimed.openedBy()));
        return detail;
    }

    @Override
    @Transactional
    public SupportViews.CaseDetail resolve(AccountPrincipal principal, UUID id) {
        SupportStore.CaseRow row = requireCase(id);
        if (!SupportAccess.resolve(principal, row.pharmacyId(), row.openedBy())) {
            throw forbidden();
        }
        SupportRules.resolve(phase(row));
        if (!store.resolve(id, principal.id(), clock.instant())) {
            throw conflict("This chat is already resolved.");
        }
        SupportStore.CaseRow resolved = requireCase(id);
        SupportViews.CaseDetail detail = detail(resolved);
        afterCommit(() -> hub.caseUpdated(detail.id(), detail.pharmacyId(), resolved.openedBy()));
        return detail;
    }

    private SupportStore.CaseRow requireCase(UUID id) {
        return store.findCase(id).orElseThrow(JdbcSupportService::missingCase);
    }

    private SupportViews.CaseDetail detail(SupportStore.CaseRow row) {
        List<SupportStore.MessageRow> messages = store.messages(row.id());
        Set<UUID> accounts = new LinkedHashSet<>();
        accounts.add(row.openedBy());
        if (row.assigneeId() != null) {
            accounts.add(row.assigneeId());
        }
        messages.forEach(message -> accounts.add(message.authorId()));
        Map<UUID, String> names = directory.displayNames(accounts);
        String pharmacyName = pharmacyName(row.pharmacyId());
        List<SupportViews.MessageView> views = messages.stream()
                .map(message -> new SupportViews.MessageView(
                        message.id(),
                        message.authorId(),
                        names.getOrDefault(message.authorId(), ""),
                        message.body(),
                        message.createdAt(),
                        SupportRules.dataUrl(message.imageType(), message.imageBytes())))
                .toList();
        SupportViews.CaseSummary summary =
                summary(row, pharmacyName, names.getOrDefault(row.openedBy(), ""), name(names, row.assigneeId()));
        return new SupportViews.CaseDetail(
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
                views);
    }

    private List<SupportViews.CaseSummary> summaries(List<SupportStore.CaseRow> rows) {
        Set<UUID> pharmacies = new LinkedHashSet<>();
        Set<UUID> accounts = new LinkedHashSet<>();
        for (SupportStore.CaseRow row : rows) {
            if (row.pharmacyId() != null) {
                pharmacies.add(row.pharmacyId());
            }
            accounts.add(row.openedBy());
            if (row.assigneeId() != null) {
                accounts.add(row.assigneeId());
            }
        }
        Map<UUID, String> pharmacyNames = directory.pharmacyNames(pharmacies);
        Map<UUID, String> names = directory.displayNames(accounts);
        return rows.stream()
                .map(row -> summary(
                        row,
                        row.pharmacyId() == null ? "" : pharmacyNames.getOrDefault(row.pharmacyId(), ""),
                        names.getOrDefault(row.openedBy(), ""),
                        name(names, row.assigneeId())))
                .toList();
    }

    private String pharmacyName(UUID pharmacyId) {
        if (pharmacyId == null) {
            return "";
        }
        return directory.pharmacyNames(Set.of(pharmacyId)).getOrDefault(pharmacyId, "");
    }

    private static SupportViews.CaseSummary summary(
            SupportStore.CaseRow row, String pharmacyName, String openedByName, String assigneeName) {
        return new SupportViews.CaseSummary(
                row.id(),
                "TKT-" + row.ticketNumber(),
                row.pharmacyId(),
                pharmacyName,
                openedByName,
                row.subject(),
                row.category(),
                row.status().wire(),
                row.assigneeId(),
                assigneeName,
                row.createdAt(),
                row.resolvedAt());
    }

    private static String name(Map<UUID, String> names, UUID id) {
        if (id == null) {
            return null;
        }
        return names.getOrDefault(id, "");
    }

    private static SupportRules.Phase phase(SupportStore.CaseRow row) {
        return new SupportRules.Phase(row.status(), row.assigneeId());
    }

    private static SupportViews.FaqView faq(SupportStore.FaqRow row) {
        return new SupportViews.FaqView(row.id(), row.question(), row.answer(), row.position(), row.published());
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    private static ApiProblem missingCase() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Support case was not found.");
    }

    private static ApiProblem missingFaq() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "FAQ was not found.");
    }
}
