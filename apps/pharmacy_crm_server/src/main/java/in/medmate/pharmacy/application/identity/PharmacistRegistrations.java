package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.identity.OutletService.Download;
import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.PharmacistRegistration;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.prescriptions.Invalid;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacistRegistrationRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** ACC-12: the entry of a pharmacist in the register of a state council, with the proof. */
@Service
public class PharmacistRegistrations {

  private static final String SLOT = "registration";

  private final PharmacistRegistrationRepository rows;
  private final AccountRepository accounts;
  private final StaffSubtypeRepository subtypes;
  private final DocumentStore documents;
  private final UploadSwap uploads;
  private final HealthAccessLog access;
  private final StaffAudit audit;
  private final TransactionTemplate transactions;
  private final AppClock clock;

  public PharmacistRegistrations(
      PharmacistRegistrationRepository rows,
      AccountRepository accounts,
      StaffSubtypeRepository subtypes,
      DocumentStore documents,
      UploadSwap uploads,
      HealthAccessLog access,
      StaffAudit audit,
      TransactionTemplate transactions,
      AppClock clock) {
    this.rows = rows;
    this.accounts = accounts;
    this.subtypes = subtypes;
    this.documents = documents;
    this.uploads = uploads;
    this.access = access;
    this.audit = audit;
    this.transactions = transactions;
    this.clock = clock;
  }

  /**
   * The check for each clinical decision: an active person, the role, and an entry that is valid
   * today. Clinical review (11) asks it. Nothing is refused by it yet.
   */
  public boolean registered(UUID accountId) {
    return accounts.findById(accountId).filter(row -> row.mayAct(clock.instant())).isPresent()
        && pharmacist(accountId)
        && rows.findById(accountId).filter(row -> row.valid(clock.today())).isPresent();
  }

  /**
   * @param proof null keeps the stored file. The first time a file is needed
   */
  public void record(
      UUID id, String numberRaw, String councilRaw, String validUntilRaw, FilePart upload) {
    Principal actor = StaffPeople.admin();
    String number = text(numberRaw, 40, "Enter the registration number.");
    String council = text(councilRaw, 80, "Enter the pharmacy council.");
    LocalDate validUntil = day(validUntilRaw);
    byte[] proof = upload == null ? null : upload.body();
    if (validUntil.isBefore(clock.today())) {
      throw ApiException.badRequest("This registration has ended already.");
    }
    check(id);
    if (proof == null && !rows.existsById(id)) {
      throw ApiException.badRequest("Choose the file with the proof.");
    }
    String type = proof == null ? null : type(proof);
    // Outside the transaction: a slow store must not hold a lock.
    String key = proof == null ? null : documents.put(id, SLOT, proof, type);
    String old;
    try {
      old =
          transactions.execute(
              state -> save(id, actor, new Entry(number, council, validUntil, key, type)));
    } catch (RuntimeException exception) {
      uploads.deletePrevious(Arrays.asList(key));
      throw exception;
    }
    uploads.deletePrevious(Arrays.asList(old));
  }

  private record Entry(
      String number, String council, LocalDate validUntil, String key, String type) {}

  /** Returns the key of the file that is not needed any more, or null. */
  private String save(UUID id, Principal actor, Entry entry) {
    accounts.lockById(id);
    check(id);
    PharmacistRegistration row = rows.findById(id).orElseGet(() -> new PharmacistRegistration(id));
    String old = row.getProofKey();
    AuditEntry change =
        AuditEntry.of("staff.registration", "staff", id)
            .change("registrationNumber", row.getNumber(), entry.number())
            .change("council", row.getCouncil(), entry.council())
            .change(
                "validUntil",
                Objects.toString(row.getValidUntil(), null),
                entry.validUntil().toString())
            .change(
                "proof",
                old == null ? null : "stored",
                entry.key() == null ? "stored" : "new file");
    row.record(
        entry.number(), entry.council(), entry.validUntil(), actor.accountId(), clock.instant());
    if (entry.key() != null) {
      row.prove(entry.key(), entry.type());
    }
    rows.saveAndFlush(row);
    audit.write(change);
    return entry.key() == null ? null : old;
  }

  public Download proof(UUID id) {
    access.guard(
        HealthAccess.STAFF_DOCUMENT,
        null,
        id.toString(),
        SLOT,
        () -> {
          if (!StaffRight.STAFF_READ.allows(CurrentPrincipal.require())) {
            throw ApiException.forbidden("Document is not available");
          }
          return id;
        });
    PharmacistRegistration row =
        rows.findById(id).orElseThrow(() -> ApiException.notFound("Document was not found"));
    byte[] body =
        documents
            .get(row.getProofKey())
            .orElseThrow(() -> ApiException.notFound("Document was not found"));
    access.viewed(HealthAccess.STAFF_DOCUMENT, id, id.toString(), SLOT, null);
    return new Download(body, row.getProofType());
  }

  private void check(UUID id) {
    if (accounts.findById(id).filter(Account::platform).isEmpty()) {
      throw ApiException.notFound("Account was not found");
    }
    if (!pharmacist(id)) {
      throw ApiException.badRequest("Give this person the role Pharmacist first.");
    }
  }

  private boolean pharmacist(UUID id) {
    return subtypes.findByAccountId(id).stream()
        .anyMatch(row -> "pharmacist".equals(row.getSubtype()));
  }

  private static String type(byte[] proof) {
    try {
      return PrescriptionRules.type(proof);
    } catch (Invalid invalid) {
      throw ApiException.badRequest("The proof must be a PDF or an image of at most 6 MB.");
    }
  }

  private static String text(String raw, int most, String problem) {
    String text = raw == null ? "" : raw.trim();
    if (text.isEmpty() || text.length() > most) {
      throw ApiException.badRequest(problem);
    }
    return text;
  }

  private static LocalDate day(String raw) {
    try {
      return LocalDate.parse(raw == null ? "" : raw.trim());
    } catch (DateTimeException exception) {
      throw ApiException.badRequest("Enter the last day of the registration.");
    }
  }
}
