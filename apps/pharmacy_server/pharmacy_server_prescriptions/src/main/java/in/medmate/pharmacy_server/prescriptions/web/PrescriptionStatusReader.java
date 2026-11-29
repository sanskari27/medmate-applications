package in.medmate.pharmacy_server.prescriptions.web;

import in.medmate.pharmacy_server.cart.web.CartPrescriptionReader;
import in.medmate.pharmacy_server.prescriptions.store.PrescriptionStore;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Adapts the prescription upload store to the cart's status reader. */
@Component
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class PrescriptionStatusReader implements CartPrescriptionReader {

    private final PrescriptionStore uploads;

    public PrescriptionStatusReader(PrescriptionStore uploads) {
        this.uploads = uploads;
    }

    @Override
    public Optional<Upload> find(UUID accountId, UUID uploadId) {
        return uploads.find(uploadId)
                .filter(upload -> upload.accountId().equals(accountId))
                .map(upload -> new Upload(upload.id(), upload.accountId(), upload.status()));
    }
}
