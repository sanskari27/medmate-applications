package in.medmate.pharmacy_server.cart.web;

import java.util.Optional;
import java.util.UUID;

/**
 * Reads prescription upload state for the cart, implemented by the prescriptions module. The
 * cart only stores the reference; status lives with the upload.
 */
public interface CartPrescriptionReader {

    /** Returns the upload status (pending, approved, rejected) when the upload exists and belongs to the account. */
    Optional<Upload> find(UUID accountId, UUID uploadId);

    record Upload(UUID id, UUID accountId, String status) {}
}
