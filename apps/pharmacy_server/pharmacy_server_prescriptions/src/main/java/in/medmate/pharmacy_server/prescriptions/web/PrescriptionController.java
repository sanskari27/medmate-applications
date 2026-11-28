package in.medmate.pharmacy_server.prescriptions.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.identity.web.Current;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class PrescriptionController {

    private final PrescriptionService prescriptions;

    public PrescriptionController(PrescriptionService prescriptions) {
        this.prescriptions = prescriptions;
    }

    @PostMapping(path = "/api/v1/customer/prescription-uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PrescriptionViews.Detail> upload(
            Authentication authentication, @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(prescriptions.upload(Current.require(authentication), file));
    }

    @GetMapping("/api/v1/customer/prescription-uploads")
    public PrescriptionViews.UploadList listMine(Authentication authentication) {
        return prescriptions.listMine(Current.require(authentication));
    }

    @GetMapping("/api/v1/customer/prescription-uploads/{id}")
    public PrescriptionViews.Detail readMine(Authentication authentication, @PathVariable UUID id) {
        return prescriptions.readMine(Current.require(authentication), id);
    }

    @GetMapping("/api/v1/customer/prescription-uploads/{id}/file")
    public ResponseEntity<byte[]> openMine(Authentication authentication, @PathVariable UUID id) {
        return file(prescriptions.openMine(Current.require(authentication), id));
    }

    @PostMapping("/api/v1/customer/prescription-uploads/{id}/cart")
    public CartViews.Cart addToCart(Authentication authentication, @PathVariable UUID id) {
        return prescriptions.addToCart(Current.require(authentication), id);
    }

    @GetMapping("/api/v1/prescription-uploads")
    public PrescriptionViews.UploadList list(
            Authentication authentication, @RequestParam(required = false) String status) {
        return prescriptions.list(Current.require(authentication), status);
    }

    @GetMapping("/api/v1/prescription-uploads/medicines")
    public PrescriptionViews.MedicineList medicines(Authentication authentication, @RequestParam String q) {
        return prescriptions.medicines(Current.require(authentication), q);
    }

    @GetMapping("/api/v1/prescription-uploads/{id}")
    public PrescriptionViews.Detail read(Authentication authentication, @PathVariable UUID id) {
        return prescriptions.read(Current.require(authentication), id);
    }

    @GetMapping("/api/v1/prescription-uploads/{id}/file")
    public ResponseEntity<byte[]> open(Authentication authentication, @PathVariable UUID id) {
        return file(prescriptions.open(Current.require(authentication), id));
    }

    @PostMapping("/api/v1/prescription-uploads/{id}/decision")
    public PrescriptionViews.Detail decide(
            Authentication authentication, @PathVariable UUID id, @RequestBody JsonNode body) {
        return prescriptions.decide(Current.require(authentication), id, body);
    }

    private static ResponseEntity<byte[]> file(DocumentStore.Stored stored) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }
}
