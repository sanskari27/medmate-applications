package in.medmate.pharmacy.application.teamchat;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.StaffRole;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.domain.teamchat.TeamChatMember;
import in.medmate.pharmacy.domain.teamchat.TeamChatMessage;
import in.medmate.pharmacy.domain.teamchat.TeamChatReceipt;
import in.medmate.pharmacy.domain.teamchat.TeamChatRules;
import in.medmate.pharmacy.domain.teamchat.TeamChatThread;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatMemberRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatMessageRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatReceiptRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatThreadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class TeamChatService {

  public record PersonView(UUID id, String displayName, String roleLabel) {}

  public record ThreadView(
      UUID id,
      String kind,
      String name,
      int unread,
      String preview,
      Instant lastMessageAt,
      List<PersonView> members) {}

  public record MessageView(
      UUID id,
      UUID threadId,
      UUID authorId,
      String authorName,
      String body,
      Instant createdAt,
      Instant editedAt,
      boolean deleted,
      String fileName,
      Long fileSize,
      int seenCount,
      List<String> seenNames) {}

  public record SearchHit(
      UUID threadId, UUID messageId, String snippet, String sender, Instant createdAt) {}

  public record FileDownload(String fileName, byte[] body) {}

  private static final Instant NEVER = Instant.EPOCH;

  private final TeamChatThreadRepository threads;
  private final TeamChatMemberRepository members;
  private final TeamChatMessageRepository messages;
  private final TeamChatReceiptRepository receipts;
  private final AccountRepository accounts;
  private final StaffSubtypeRepository subtypes;
  private final AppClock clock;
  private final StaffAudit audit;
  private final TeamChatEvents events;

  public TeamChatService(
      TeamChatThreadRepository threads,
      TeamChatMemberRepository members,
      TeamChatMessageRepository messages,
      TeamChatReceiptRepository receipts,
      AccountRepository accounts,
      StaffSubtypeRepository subtypes,
      AppClock clock,
      StaffAudit audit,
      TeamChatEvents events) {
    this.threads = threads;
    this.members = members;
    this.messages = messages;
    this.receipts = receipts;
    this.accounts = accounts;
    this.subtypes = subtypes;
    this.clock = clock;
    this.audit = audit;
    this.events = events;
  }

  @Transactional(readOnly = true)
  public List<PersonView> people(Principal principal) {
    enter(principal);
    return activePeople().stream().map(this::person).toList();
  }

  @Transactional
  public List<ThreadView> threads(Principal principal) {
    enter(principal);
    List<ThreadView> rows = new ArrayList<>();
    rows.add(view(team(), principal.accountId()));
    List<TeamChatThread> mine = new ArrayList<>();
    for (TeamChatMember member : members.findByAccountId(principal.accountId())) {
      if (member.getThreadId().equals(TeamChatRules.TEAM_ID)) {
        continue;
      }
      threads.findById(member.getThreadId()).ifPresent(mine::add);
    }
    mine.sort(
        Comparator.comparing(
                TeamChatThread::getLastMessageAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(TeamChatThread::getId));
    for (TeamChatThread thread : mine) {
      rows.add(view(thread, principal.accountId()));
    }
    return rows;
  }

  @Transactional
  public ThreadView direct(Principal principal, UUID otherId) {
    enter(principal);
    check(
        () -> {
          TeamChatRules.notSelf(principal.accountId(), otherId);
          return Boolean.TRUE;
        });
    Account other = active(otherId);
    UUID[] pair = TeamChatRules.pair(principal.accountId(), other.getId());
    TeamChatThread thread =
        threads
            .findByDirectLowAndDirectHigh(pair[0], pair[1])
            .orElseGet(
                () -> {
                  TeamChatThread created =
                      threads.save(
                          TeamChatThread.direct(
                              pair[0], pair[1], principal.accountId(), clock.instant()));
                  members.save(TeamChatMember.join(created.getId(), pair[0], clock.instant()));
                  members.save(TeamChatMember.join(created.getId(), pair[1], clock.instant()));
                  return created;
                });
    audit.write(AuditEntry.of("chat.direct", "chat", thread.getId()));
    return view(thread, principal.accountId());
  }

  @Transactional
  public ThreadView group(Principal principal, String nameRaw, List<UUID> memberIds) {
    enter(principal);
    String name = check(() -> TeamChatRules.groupName(nameRaw));
    Set<UUID> ids = new LinkedHashSet<>();
    ids.add(principal.accountId());
    if (memberIds != null) {
      ids.addAll(memberIds);
    }
    for (UUID id : ids) {
      active(id);
    }
    Instant now = clock.instant();
    TeamChatThread thread = threads.save(TeamChatThread.group(name, principal.accountId(), now));
    for (UUID id : ids) {
      members.save(TeamChatMember.join(thread.getId(), id, now));
    }
    audit.write(AuditEntry.of("chat.group", "chat", thread.getId()));
    events.threadUpdated(thread.getId(), ids);
    return view(thread, principal.accountId());
  }

  @Transactional
  public ThreadView addMember(Principal principal, UUID threadId, UUID accountId) {
    enter(principal);
    TeamChatThread thread = groupOf(principal, threadId);
    active(accountId);
    if (members.findByThreadIdAndAccountId(threadId, accountId).isEmpty()) {
      members.save(TeamChatMember.join(threadId, accountId, clock.instant()));
    }
    audit.write(AuditEntry.of("chat.member", "chat", threadId));
    events.threadUpdated(threadId, audience(thread));
    return view(thread, principal.accountId());
  }

  @Transactional
  public void removeMember(Principal principal, UUID threadId, UUID accountId) {
    enter(principal);
    TeamChatThread thread = groupOf(principal, threadId);
    members
        .findByThreadIdAndAccountId(threadId, accountId)
        .orElseThrow(() -> ApiException.notFound(TeamChatRules.MISSING));
    Set<UUID> audience = new HashSet<>(audience(thread));
    members.deleteByThreadIdAndAccountId(threadId, accountId);
    if (members.countByThreadId(threadId) == 0) {
      threads.delete(thread);
    }
    audit.write(AuditEntry.of("chat.member", "chat", threadId));
    events.threadUpdated(threadId, audience);
  }

  @Transactional
  public List<MessageView> messages(Principal principal, UUID threadId) {
    enter(principal);
    TeamChatThread thread = open(principal, threadId);
    return views(messages.findByThreadIdOrderByCreatedAtAscIdAsc(thread.getId()));
  }

  @Transactional
  public MessageView send(Principal principal, UUID threadId, String text, MultipartFile file) {
    enter(principal);
    TeamChatThread thread = open(principal, threadId);
    byte[] bytes = bytes(file);
    String fileName = null;
    String fileType = null;
    if (bytes != null) {
      check(
          () -> {
            TeamChatRules.fileSize(bytes.length);
            return Boolean.TRUE;
          });
      fileName = check(() -> TeamChatRules.fileName(file.getOriginalFilename()));
      fileType =
          file.getContentType() == null || file.getContentType().isBlank()
              ? "application/octet-stream"
              : file.getContentType();
    }
    boolean hasFile = bytes != null;
    String body = check(() -> TeamChatRules.body(text, hasFile));
    Instant now = clock.instant();
    TeamChatMessage saved =
        messages.save(
            TeamChatMessage.create(
                thread.getId(), principal.accountId(), body, now, fileName, fileType, bytes));
    thread.touch(now);
    threads.save(thread);
    audit.write(AuditEntry.of("chat.message", "chat", saved.getId()));
    MessageView view = views(List.of(saved)).get(0);
    events.messageCreated(thread.getId(), view, audience(thread));
    return view;
  }

  @Transactional
  public MessageView edit(Principal principal, UUID messageId, String text) {
    enter(principal);
    TeamChatMessage message = live(messageId);
    TeamChatThread thread = open(principal, message.getThreadId());
    check(
        () -> {
          TeamChatRules.sender(message.getAuthorId(), principal.accountId(), message.deleted());
          return Boolean.TRUE;
        });
    boolean hasFile = message.getFileBytes() != null;
    String body = check(() -> TeamChatRules.body(text, hasFile));
    message.edit(body, clock.instant());
    messages.save(message);
    audit.write(AuditEntry.of("chat.edit", "chat", message.getId()));
    MessageView view = views(List.of(message)).get(0);
    events.messageUpdated(thread.getId(), view, audience(thread));
    return view;
  }

  @Transactional
  public MessageView delete(Principal principal, UUID messageId) {
    enter(principal);
    TeamChatMessage message = live(messageId);
    TeamChatThread thread = open(principal, message.getThreadId());
    check(
        () -> {
          TeamChatRules.sender(message.getAuthorId(), principal.accountId(), message.deleted());
          return Boolean.TRUE;
        });
    message.delete(clock.instant());
    messages.save(message);
    audit.write(AuditEntry.of("chat.delete", "chat", message.getId()));
    MessageView view = views(List.of(message)).get(0);
    events.messageUpdated(thread.getId(), view, audience(thread));
    return view;
  }

  @Transactional
  public FileDownload file(Principal principal, UUID messageId) {
    enter(principal);
    TeamChatMessage message = live(messageId);
    open(principal, message.getThreadId());
    if (message.deleted() || message.getFileBytes() == null) {
      throw ApiException.notFound(TeamChatRules.MISSING);
    }
    return new FileDownload(message.getFileName(), message.getFileBytes());
  }

  @Transactional
  public void read(Principal principal, UUID threadId) {
    enter(principal);
    TeamChatThread thread = open(principal, threadId);
    Instant now = clock.instant();
    TeamChatMember member = member(thread, principal.accountId());
    member.read(now);
    members.save(member);
    List<TeamChatMessage> rows = messages.findByThreadIdOrderByCreatedAtAscIdAsc(thread.getId());
    CollectionAudience audience = new CollectionAudience(audience(thread));
    for (TeamChatMessage message : rows) {
      if (message.deleted() || message.getAuthorId().equals(principal.accountId())) {
        continue;
      }
      if (receipts.existsByMessageIdAndAccountId(message.getId(), principal.accountId())) {
        continue;
      }
      receipts.save(TeamChatReceipt.of(message.getId(), principal.accountId(), now));
      events.messageRead(thread.getId(), message.getId(), principal.accountId(), now, audience.ids);
    }
    audit.write(AuditEntry.of("chat.read", "chat", thread.getId()));
  }

  @Transactional
  public List<SearchHit> search(Principal principal, String queryRaw) {
    enter(principal);
    String query = check(() -> TeamChatRules.search(queryRaw)).replace("%", "").replace("_", "");
    if (query.isEmpty()) {
      throw ApiException.badRequest(TeamChatRules.SEARCH);
    }
    List<UUID> ids = visibleIds(principal.accountId());
    Map<UUID, String> names = names();
    List<SearchHit> hits = new ArrayList<>();
    for (TeamChatMessage message : messages.search(ids, query)) {
      String snippet = message.getBody();
      if (snippet.isBlank()) {
        snippet = message.getFileName();
      }
      hits.add(
          new SearchHit(
              message.getThreadId(),
              message.getId(),
              snippet,
              names.getOrDefault(message.getAuthorId(), "Staff"),
              message.getCreatedAt()));
      if (hits.size() == 50) {
        break;
      }
    }
    return hits;
  }

  private void enter(Principal principal) {
    try {
      TeamChatRules.requireUse(principal);
    } catch (TeamChatRules.Invalid invalid) {
      throw ApiException.forbidden(invalid.getMessage());
    }
  }

  private TeamChatThread team() {
    return threads
        .findById(TeamChatRules.TEAM_ID)
        .orElseThrow(() -> ApiException.notFound(TeamChatRules.MISSING));
  }

  private void teamMember(UUID accountId) {
    if (members.findByThreadIdAndAccountId(TeamChatRules.TEAM_ID, accountId).isEmpty()) {
      members.save(TeamChatMember.join(TeamChatRules.TEAM_ID, accountId, clock.instant()));
    }
  }

  private TeamChatThread open(Principal principal, UUID threadId) {
    TeamChatThread thread =
        threads.findById(threadId).orElseThrow(() -> ApiException.notFound(TeamChatRules.MISSING));
    if ("team".equals(thread.getKind())) {
      return thread;
    }
    if (members.findByThreadIdAndAccountId(threadId, principal.accountId()).isEmpty()) {
      throw ApiException.notFound(TeamChatRules.MISSING);
    }
    return thread;
  }

  private TeamChatThread groupOf(Principal principal, UUID threadId) {
    TeamChatThread thread = open(principal, threadId);
    if (!"group".equals(thread.getKind())) {
      throw ApiException.badRequest(TeamChatRules.TEAM_FIXED);
    }
    return thread;
  }

  private TeamChatMember member(TeamChatThread thread, UUID accountId) {
    return members
        .findByThreadIdAndAccountId(thread.getId(), accountId)
        .orElseGet(
            () -> members.save(TeamChatMember.join(thread.getId(), accountId, clock.instant())));
  }

  private TeamChatMessage live(UUID messageId) {
    return messages
        .findById(messageId)
        .orElseThrow(() -> ApiException.notFound(TeamChatRules.MISSING));
  }

  private Account active(UUID id) {
    Account account =
        accounts.findById(id).orElseThrow(() -> ApiException.badRequest(TeamChatRules.PERSON));
    if (!account.platform() || !account.mayAct(clock.instant())) {
      throw ApiException.badRequest(TeamChatRules.PERSON);
    }
    return account;
  }

  private List<Account> activePeople() {
    Instant now = clock.instant();
    return accounts.platform().stream()
        .filter(account -> account.mayAct(now))
        .sorted(
            Comparator.comparing(
                    Account::getDisplayName, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(Account::getPhone))
        .toList();
  }

  private Set<UUID> audience(TeamChatThread thread) {
    if ("team".equals(thread.getKind())) {
      Set<UUID> ids = new LinkedHashSet<>();
      for (Account account : activePeople()) {
        ids.add(account.getId());
      }
      return ids;
    }
    Set<UUID> ids = new LinkedHashSet<>();
    for (TeamChatMember member : members.findByThreadId(thread.getId())) {
      ids.add(member.getAccountId());
    }
    return ids;
  }

  private List<UUID> visibleIds(UUID accountId) {
    teamMember(accountId);
    List<UUID> ids = new ArrayList<>();
    ids.add(TeamChatRules.TEAM_ID);
    for (TeamChatMember member : members.findByAccountId(accountId)) {
      if (!ids.contains(member.getThreadId())) {
        ids.add(member.getThreadId());
      }
    }
    return ids;
  }

  private ThreadView view(TeamChatThread thread, UUID me) {
    TeamChatMember mine = members.findByThreadIdAndAccountId(thread.getId(), me).orElse(null);
    Instant since = mine == null || mine.getLastReadAt() == null ? NEVER : mine.getLastReadAt();
    int unread = (int) messages.unread(thread.getId(), me, since);
    List<TeamChatMessage> rows = messages.findByThreadIdOrderByCreatedAtAscIdAsc(thread.getId());
    String preview = "";
    if (!rows.isEmpty()) {
      TeamChatMessage last = rows.get(rows.size() - 1);
      preview = last.deleted() ? "Message deleted" : last.getBody();
      if (!last.deleted() && preview.isBlank()) {
        preview = last.getFileName();
      }
    }
    String name = thread.getName();
    if ("team".equals(thread.getKind())) {
      name = "Team";
    } else if ("direct".equals(thread.getKind())) {
      UUID other =
          thread.getDirectLow().equals(me) ? thread.getDirectHigh() : thread.getDirectLow();
      name = names().getOrDefault(other, "Staff");
    }
    List<PersonView> people = new ArrayList<>();
    for (UUID id : audience(thread)) {
      accounts.findById(id).ifPresent(account -> people.add(person(account)));
    }
    return new ThreadView(
        thread.getId(), thread.getKind(), name, unread, preview, thread.getLastMessageAt(), people);
  }

  private List<MessageView> views(List<TeamChatMessage> rows) {
    Map<UUID, String> names = names();
    List<UUID> ids = rows.stream().map(TeamChatMessage::getId).toList();
    Map<UUID, List<TeamChatReceipt>> byMessage = new HashMap<>();
    if (!ids.isEmpty()) {
      for (TeamChatReceipt receipt : receipts.findByMessageIdIn(ids)) {
        byMessage.computeIfAbsent(receipt.getMessageId(), key -> new ArrayList<>()).add(receipt);
      }
    }
    List<MessageView> views = new ArrayList<>();
    for (TeamChatMessage message : rows) {
      List<String> seen = new ArrayList<>();
      for (TeamChatReceipt receipt : byMessage.getOrDefault(message.getId(), List.of())) {
        seen.add(names.getOrDefault(receipt.getAccountId(), "Staff"));
      }
      Long size = message.getFileBytes() == null ? null : (long) message.getFileBytes().length;
      views.add(
          new MessageView(
              message.getId(),
              message.getThreadId(),
              message.getAuthorId(),
              names.getOrDefault(message.getAuthorId(), "Staff"),
              message.deleted() ? "" : message.getBody(),
              message.getCreatedAt(),
              message.getEditedAt(),
              message.deleted(),
              message.deleted() ? null : message.getFileName(),
              message.deleted() ? null : size,
              seen.size(),
              seen));
    }
    return views;
  }

  private PersonView person(Account account) {
    return new PersonView(account.getId(), display(account), role(account));
  }

  private String display(Account account) {
    String name = account.getDisplayName();
    return name == null || name.isBlank() ? "Staff" : name;
  }

  private String role(Account account) {
    if ("admin".equals(account.getAccountType())) {
      return "Platform admin";
    }
    List<String> labels = new ArrayList<>();
    for (StaffRole role : StaffRole.values()) {
      if (role == StaffRole.ADMIN) {
        continue;
      }
      for (StaffSubtypeRow row : subtypes.findByAccountId(account.getId())) {
        if (role.key().equals(row.getSubtype())) {
          labels.add(role.label());
        }
      }
    }
    return labels.isEmpty() ? "Staff" : String.join(", ", labels);
  }

  private Map<UUID, String> names() {
    Map<UUID, String> names = new HashMap<>();
    for (Account account : accounts.platform()) {
      names.put(account.getId(), display(account));
    }
    return names;
  }

  private static byte[] bytes(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    try {
      return file.getBytes();
    } catch (IOException exception) {
      throw ApiException.badRequest(TeamChatRules.FILE_NAME);
    }
  }

  private static <T> T check(Supplier<T> work) {
    try {
      return work.get();
    } catch (TeamChatRules.Invalid invalid) {
      if (invalid.forbidden()) {
        throw ApiException.forbidden(invalid.getMessage());
      }
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private record CollectionAudience(Set<UUID> ids) {}
}
