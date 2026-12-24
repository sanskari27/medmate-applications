package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.riders.RiderBank;
import in.medmate.pharmacy.domain.riders.RiderDocument;
import in.medmate.pharmacy.domain.riders.RiderOnboarding;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Input;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Paper;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Shot;
import in.medmate.pharmacy.domain.riders.RiderPhoto;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.riders.RiderDocumentRepository;
import in.medmate.pharmacy.persistence.riders.RiderPhotoRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RiderProfileWrites {

  private final RiderProfileRepository profiles;
  private final RiderDocumentRepository documents;
  private final RiderPhotoRepository photos;
  private final DocumentStore store;
  private final UploadSwap swap;
  private final AppClock clock;
  private final RiderBankHold hold;
  private final TransactionTemplate transactions;

  public RiderProfileWrites(
      RiderProfileRepository profiles,
      RiderDocumentRepository documents,
      RiderPhotoRepository photos,
      DocumentStore store,
      UploadSwap swap,
      AppClock clock,
      RiderBankHold hold,
      TransactionTemplate transactions) {
    this.profiles = profiles;
    this.documents = documents;
    this.photos = photos;
    this.store = store;
    this.swap = swap;
    this.clock = clock;
    this.hold = hold;
    this.transactions = transactions;
  }

  /**
   * The files go out between two transactions. The app sends the state of the rider all the time,
   * and it must not wait for a slow upload.
   *
   * @return the keys of the files that nobody needs any more
   */
  public List<String> apply(UUID accountId, Input input) {
    // A wrong value is refused here, before any file is sent.
    Draft checked = transactions.execute(status -> check(accountId, input));
    List<String> fresh = new ArrayList<>();
    AtomicBoolean written = new AtomicBoolean();
    try {
      upload(accountId, checked, fresh);
      return transactions.execute(
          status -> {
            List<String> stale = write(accountId, input, fresh.iterator());
            written.set(true);
            return stale;
          });
    } catch (RuntimeException ex) {
      // When only the commit failed, the rows can be saved, so their files must stay.
      if (!written.get()) {
        swap.deletePrevious(fresh);
      }
      throw ex;
    }
  }

  private Draft check(UUID accountId, Input input) {
    profiles.openIfMissing(accountId, clock.instant());
    RiderProfile profile = profiles.findById(accountId).orElseThrow();
    return RiderOnboarding.prepare(state(profile), input, clock.today());
  }

  private void upload(UUID accountId, Draft draft, List<String> fresh) {
    for (Paper paper : draft.documents()) {
      fresh.add(put(accountId + "/documents/" + paper.slot(), paper.body(), paper.contentType()));
    }
    for (Shot shot : draft.photos()) {
      fresh.add(put(accountId + "/photos/" + UUID.randomUUID(), shot.body(), shot.contentType()));
    }
  }

  private String put(String path, byte[] body, String contentType) {
    return store.put(RiderRules.FILES, path, body, contentType);
  }

  /** The profile can be another one since the check, so the same rules run again under the lock. */
  private List<String> write(UUID accountId, Input input, Iterator<String> keys) {
    RiderProfile profile =
        profiles.lock(accountId).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
    RiderBank bank = profile.bank();
    String email = profile.getEmail();
    boolean approved = "approved".equals(profile.getVerificationStatus());
    Draft draft = RiderOnboarding.prepare(state(profile), input, clock.today());
    List<String> stale = new ArrayList<>();
    writeDocuments(accountId, draft, keys, stale);
    writePhotos(accountId, draft, keys, stale);
    profile.apply(draft, clock.instant());
    hold.saved(profile, bank, email, approved);
    // So that a row that the database refuses fails here and not in the commit.
    profiles.flush();
    return stale;
  }

  private RiderOnboarding.State state(RiderProfile profile) {
    List<RiderDocument> rows = documents.findByAccountId(profile.getAccountId());
    int count = photos.findByAccountIdOrderByCreatedAtAscIdAsc(profile.getAccountId()).size();
    return profile.state(
        count,
        slot(rows, "aadhaar"),
        slot(rows, "pan"),
        slot(rows, "driving_licence"),
        slot(rows, "registration_certificate"),
        slot(rows, "insurance"));
  }

  private void writeDocuments(
      UUID accountId, Draft draft, Iterator<String> keys, List<String> stale) {
    for (Paper paper : draft.documents()) {
      String key = keys.next();
      RiderDocument existing =
          documents.findByAccountIdAndSlot(accountId, paper.slot()).orElse(null);
      if (existing == null) {
        documents.save(
            RiderDocument.create(
                accountId, paper.slot(), key, paper.contentType(), paper.fileName()));
      } else {
        stale.add(existing.getObjectKey());
        existing.replace(key, paper.contentType(), paper.fileName());
      }
    }
  }

  private void writePhotos(UUID accountId, Draft draft, Iterator<String> keys, List<String> stale) {
    if (draft.photos().isEmpty()) {
      return;
    }
    for (RiderPhoto photo : photos.findByAccountIdOrderByCreatedAtAscIdAsc(accountId)) {
      stale.add(photo.getObjectKey());
      photos.delete(photo);
    }
    for (Shot shot : draft.photos()) {
      photos.save(
          RiderPhoto.create(
              UUID.randomUUID(),
              accountId,
              keys.next(),
              shot.contentType(),
              shot.latitude(),
              shot.longitude(),
              clock.instant()));
    }
  }

  private static boolean slot(List<RiderDocument> rows, String slot) {
    for (RiderDocument row : rows) {
      if (slot.equals(row.getSlot())) {
        return true;
      }
    }
    return false;
  }
}
