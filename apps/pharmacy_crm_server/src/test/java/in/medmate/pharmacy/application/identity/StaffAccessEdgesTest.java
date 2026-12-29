package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.approvals.ApprovalAction.Run;
import in.medmate.pharmacy.application.approvals.Approvals;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.identity.ports.SecretHasher;
import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.application.support.SupportEvents;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PharmacistRegistration;
import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.AdminSuspensionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacistRegistrationRepository;
import in.medmate.pharmacy.persistence.identity.RecoveryCodeRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** What only a race or a broken store can cause. LaunchAccessIT has the rest. */
class StaffAccessEdgesTest {

  private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final StaffSubtypeRepository subtypes = mock(StaffSubtypeRepository.class);
  private final StaffAudit audit = mock(StaffAudit.class);
  private final TransactionTemplate transactions = mock(TransactionTemplate.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneOffset.UTC));
  private final UUID id = UUID.randomUUID();
  private final Account admin = new Account(id, "+919800000001", "admin", "Asha", NOW);

  @BeforeEach
  @SuppressWarnings("unchecked")
  void signIn() {
    CurrentPrincipal.set(new Principal(id, AccountKind.ADMIN, null));
    when(accounts.findById(id)).thenReturn(Optional.of(admin));
    when(accounts.lockById(id)).thenReturn(Optional.of(admin));
    when(transactions.execute(any()))
        .thenAnswer(
            call ->
                ((TransactionCallback<Object>) call.getArgument(0))
                    .doInTransaction(mock(TransactionStatus.class)));
    doAnswer(
            call -> {
              ((Consumer<TransactionStatus>) call.getArgument(0))
                  .accept(mock(TransactionStatus.class));
              return null;
            })
        .when(transactions)
        .executeWithoutResult(any());
  }

  @AfterEach
  void signOut() {
    CurrentPrincipal.clear();
  }

  /** Making the codes takes a second. The access can end in that second. */
  @Test
  void anAdminWhoWasStoppedMeanwhileGetsNoCodes() { // 01 ACC-13
    RecoveryCodeRepository codes = mock(RecoveryCodeRepository.class);
    SecretHasher secrets = mock(SecretHasher.class);
    when(secrets.random(anyString(), anyInt())).thenReturn("K7QF9XWM2P");
    RecoveryCodes service =
        new RecoveryCodes(codes, accounts, secrets, mock(Outbox.class), audit, transactions, clock);
    admin.setDisabled(true);
    assertThatThrownBy(service::create).hasMessage("Session was not accepted.");
    verify(codes, never()).deleteAll(id);
    admin.enable();
    assertThat(service.create().codes()).hasSize(10).contains("0-K7QF9-XWM2P", "9-K7QF9-XWM2P");
  }

  @Test
  void aProofThatWasNotRecordedIsDeletedAgain() { // 01 ACC-12
    PharmacistRegistrationRepository rows = mock(PharmacistRegistrationRepository.class);
    DocumentStore store = mock(DocumentStore.class);
    PharmacistRegistrations service =
        new PharmacistRegistrations(
            rows,
            accounts,
            subtypes,
            store,
            new UploadSwap(store),
            mock(HealthAccessLog.class),
            audit,
            transactions,
            clock);
    when(subtypes.findByAccountId(id))
        .thenReturn(List.of(new StaffSubtypeRow(UUID.randomUUID(), id, "pharmacist")));
    when(rows.findById(id)).thenReturn(Optional.empty());
    when(store.put(any(), any(), any(), any())).thenReturn("new-key");
    when(rows.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("down"));
    FilePart proof = new FilePart("application/pdf", "%PDF-1.4".getBytes());
    assertThatThrownBy(() -> service.record(id, "KA-1", "Karnataka", "2027-01-01", proof))
        .isInstanceOf(DataIntegrityViolationException.class);
    verify(store).delete("new-key");

    PharmacistRegistration row = new PharmacistRegistration(id);
    row.record("KA-1", "Karnataka", LocalDate.of(2027, 1, 1), id, NOW);
    row.prove("gone", "application/pdf");
    assertThat(row.getAccountId()).isEqualTo(id);
    when(rows.findById(id)).thenReturn(Optional.of(row));
    when(store.get("gone")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.proof(id)).hasMessage("Document was not found");
  }

  /** The index of the database is the last word when two people add one number. */
  @Test
  void aNumberThatSomebodyElseTookAtTheSameMomentIsRefused() { // 01 ACC-2, ACC-6
    when(accounts.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("race"));
    IdentityCommits commits = mock(IdentityCommits.class);
    when(commits.admit(any(), any())).thenReturn(true);
    StaffPeople people =
        new StaffPeople(
            accounts,
            subtypes,
            mock(RefreshSessionRepository.class),
            mock(AdminSuspensionRepository.class),
            mock(PharmacistRegistrationRepository.class),
            mock(RecoveryCodeRepository.class),
            mock(OpenWork.class),
            mock(Approvals.class),
            commits,
            mock(Outbox.class),
            mock(SupportEvents.class),
            mock(in.medmate.pharmacy.application.teamchat.TeamChatEvents.class),
            mock(HealthAccessLog.class),
            audit,
            clock);
    assertThatThrownBy(() -> people.create("9800000009", "Ravi", "r@x.example", List.of("support")))
        .hasMessage(AdminCreation.TAKEN);

    AdminCreation creation = new AdminCreation(accounts, mock(Outbox.class));
    JsonNode values =
        new ObjectMapper()
            .valueToTree(
                Map.of(
                    "accountId",
                    UUID.randomUUID().toString(),
                    "askedBy",
                    id.toString(),
                    "displayName",
                    "Ravi",
                    "phone",
                    "+919800000009",
                    "email",
                    "r@x.example"));
    assertThatThrownBy(() -> creation.run(new Run(UUID.randomUUID(), values, NOW, entry -> {})))
        .hasMessage(AdminCreation.TAKEN);
    assertThat(creation.pays()).isFalse();
    assertThat(
            new AdminRemoval(accounts, mock(AccessEnds.class), mock(OpenWork.class), clock).pays())
        .isFalse();
    assertThat(new AdminEnable(accounts, mock(AccessEnds.class), clock).pays()).isFalse();
  }
}
