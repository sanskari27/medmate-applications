package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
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
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderProfileWrites {

  private final RiderProfileRepository profiles;
  private final RiderDocumentRepository documents;
  private final RiderPhotoRepository photos;
  private final DocumentStore store;
  private final UploadSwap swap;
  private final AppClock clock;

  public RiderProfileWrites(
      RiderProfileRepository profiles,
      RiderDocumentRepository documents,
      RiderPhotoRepository photos,
      DocumentStore store,
      UploadSwap swap,
      AppClock clock) {
    this.profiles = profiles;
    this.documents = documents;
    this.photos = photos;
    this.store = store;
    this.swap = swap;
    this.clock = clock;
  }

  @Transactional
  public List<String> apply(UUID accountId, Input input) {
    RiderProfile profile =
        profiles.lock(accountId).orElseThrow(() -> ApiException.notFound(RiderRules.NOT_FOUND));
    Draft draft = RiderOnboarding.prepare(state(profile), input, clock.today());
    List<String> fresh = new ArrayList<>();
    List<String> stale = new ArrayList<>();
    try {
      writeDocuments(accountId, draft, fresh, stale);
      writePhotos(accountId, draft, fresh, stale);
      profile.apply(draft, clock.instant());
    } catch (RuntimeException ex) {
      // The database rolls back. Drop objects that never became the saved row.
      swap.deletePrevious(fresh);
      throw ex;
    }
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

  private void writeDocuments(UUID accountId, Draft draft, List<String> fresh, List<String> stale) {
    for (Paper paper : draft.documents()) {
      String key =
          store.put(
              RiderRules.FILES,
              accountId + "/documents/" + paper.slot(),
              paper.body(),
              paper.contentType());
      fresh.add(key);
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

  private void writePhotos(UUID accountId, Draft draft, List<String> fresh, List<String> stale) {
    if (draft.photos().isEmpty()) {
      return;
    }
    for (RiderPhoto photo : photos.findByAccountIdOrderByCreatedAtAscIdAsc(accountId)) {
      stale.add(photo.getObjectKey());
      photos.delete(photo);
    }
    for (Shot shot : draft.photos()) {
      UUID id = UUID.randomUUID();
      String key =
          store.put(RiderRules.FILES, accountId + "/photos/" + id, shot.body(), shot.contentType());
      fresh.add(key);
      photos.save(
          RiderPhoto.create(
              id,
              accountId,
              key,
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
