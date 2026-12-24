package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.UploadSwap.Staged;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.Pharmacy.InvoiceDraft;
import in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft;
import in.medmate.pharmacy.domain.identity.PharmacyChecks;
import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import in.medmate.pharmacy.domain.identity.PharmacyMails;
import in.medmate.pharmacy.domain.identity.ReviewRules;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyHourRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutletCommits {

  private final PharmacyRepository pharmacies;
  private final PharmacyDocumentRepository documents;
  private final PharmacyHourRepository hours;
  private final PharmacyMail mail;

  public OutletCommits(
      PharmacyRepository pharmacies,
      PharmacyDocumentRepository documents,
      PharmacyHourRepository hours,
      PharmacyMail mail) {
    this.pharmacies = pharmacies;
    this.documents = documents;
    this.hours = hours;
    this.mail = mail;
  }

  @Transactional
  public List<String> saveSubmission(
      UUID pharmacyId,
      OutletDraft draft,
      List<PharmacyChecks.DayHours> opening,
      List<Staged> staged,
      Instant now) {
    Pharmacy pharmacy = load(pharmacyId);
    if (ReviewRules.submit(pharmacy.getVerificationStatus()) == null) {
      throw ApiException.conflict("The application is already under review");
    }
    pharmacy.applySubmission(draft, now);
    pharmacies.save(pharmacy);
    replaceHours(pharmacyId, opening);
    mail.send(pharmacy, PharmacyMails.received());
    return swapDocuments(pharmacyId, staged, List.of());
  }

  @Transactional
  public List<String> saveProfile(
      UUID pharmacyId,
      OutletDraft draft,
      List<PharmacyChecks.DayHours> opening,
      List<Staged> staged,
      List<String> removed,
      boolean reopen,
      Instant now) {
    Pharmacy pharmacy = load(pharmacyId);
    pharmacy.applyProfile(draft, reopen, now);
    pharmacies.save(pharmacy);
    if (opening != null) {
      replaceHours(pharmacyId, opening);
    }
    if (reopen) {
      mail.send(pharmacy, PharmacyMails.changesReceived());
    }
    return swapDocuments(pharmacyId, staged, removed);
  }

  @Transactional
  public List<String> saveInvoice(
      UUID pharmacyId, InvoiceDraft draft, List<Staged> staged, boolean reopen, Instant now) {
    Pharmacy pharmacy = load(pharmacyId);
    pharmacy.applyInvoice(draft, reopen, now);
    pharmacies.save(pharmacy);
    if (reopen) {
      mail.send(pharmacy, PharmacyMails.changesReceived());
    }
    return swapDocuments(pharmacyId, staged, List.of());
  }

  private void replaceHours(UUID pharmacyId, List<PharmacyChecks.DayHours> opening) {
    if (opening == null) {
      return;
    }
    hours.deleteByPharmacyId(pharmacyId);
    // Hibernate flushes inserts before deletes, which collides with pharmacy_hours_once.
    hours.flush();
    for (PharmacyChecks.DayHours day : opening) {
      hours.save(
          new PharmacyHour(
              UUID.randomUUID(),
              pharmacyId,
              day.day(),
              day.closed(),
              day.opensAt(),
              day.closesAt()));
    }
  }

  private List<String> swapDocuments(UUID pharmacyId, List<Staged> staged, List<String> removed) {
    List<String> previous = new ArrayList<>();
    for (Staged file : staged) {
      var existing = documents.findByPharmacyIdAndSlot(pharmacyId, file.slot());
      if (existing.isPresent()) {
        previous.add(existing.get().getObjectKey());
        existing.get().replace(file.objectKey(), file.contentType());
        documents.save(existing.get());
      } else {
        documents.save(
            new PharmacyDocument(
                UUID.randomUUID(), pharmacyId, file.slot(), file.objectKey(), file.contentType()));
      }
    }
    for (String slot : removed) {
      var existing = documents.findByPharmacyIdAndSlot(pharmacyId, slot);
      if (existing.isEmpty()) {
        continue;
      }
      previous.add(existing.get().getObjectKey());
      documents.delete(existing.get());
    }
    return previous;
  }

  /** Locked, because a decision of the review can arrive at the same moment. */
  private Pharmacy load(UUID pharmacyId) {
    return pharmacies
        .lockById(pharmacyId)
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }
}
