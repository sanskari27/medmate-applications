package in.medmate.pharmacy_server.riders;

import in.medmate.pharmacy_server.identity.phone.PhoneNumbers;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class RiderRules {

    public static final int DOCUMENT_MAX = 5 * 1024 * 1024;
    public static final int PHOTO_MAX = 2 * 1024 * 1024;
    public static final int PHOTO_MIN_COUNT = 2;
    public static final int PHOTO_MAX_COUNT = 5;
    public static final int NAME_MAX = 120;
    public static final int EMAIL_MAX = 254;
    public static final int COMMENT_MAX = 2000;

    private static final Set<String> DOCUMENTS = Set.of("image/jpeg", "image/png", "application/pdf");
    private static final Set<String> PHOTOS = Set.of("image/jpeg", "image/png");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern AADHAAR = Pattern.compile("^[0-9]{12}$");
    private static final Pattern PAN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
    private static final Pattern LICENCE = Pattern.compile("^[A-Za-z0-9/-]{5,30}$");

    private RiderRules() {}

    public record Upload(String fileName, String contentType, byte[] body) {}

    public record PhotoUpload(Upload file, double latitude, double longitude) {}

    public record Current(
            RiderPartnerType partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber,
            Map<RiderDocumentSlot, Boolean> documents,
            int photoCount,
            RiderVerificationStatus status,
            boolean online) {}

    public record Patch(
            RiderPartnerType partnerType,
            boolean partnerTypePresent,
            String name,
            boolean namePresent,
            String whatsappNumber,
            boolean whatsappPresent,
            String email,
            boolean emailPresent,
            String aadhaarNumber,
            boolean aadhaarPresent,
            String panNumber,
            boolean panPresent,
            String drivingLicenceNumber,
            boolean drivingLicencePresent,
            String registrationCertificateNumber,
            boolean registrationPresent,
            Map<RiderDocumentSlot, Upload> documents,
            List<PhotoUpload> photos) {}

    public record Values(
            RiderPartnerType partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber) {}

    public record Prepared(
            Values values,
            Map<RiderDocumentSlot, Upload> documents,
            List<PhotoUpload> photos,
            boolean complete,
            String problem,
            String conflict) {}

    public static Prepared prepare(Current current, Patch patch) {
        if (current == null) {
            current = empty();
        }
        if (patch == null) {
            patch = emptyPatch();
        }

        String locked = lockedProblem(current, patch);
        if (locked != null) {
            return new Prepared(null, Map.of(), List.of(), false, null, locked);
        }

        RiderPartnerType partnerType = patch.partnerTypePresent() ? patch.partnerType() : current.partnerType();
        String name = patch.namePresent() ? patch.name() : current.name();
        String whatsapp = patch.whatsappPresent() ? patch.whatsappNumber() : current.whatsappNumber();
        String email = patch.emailPresent() ? patch.email() : current.email();
        String aadhaar = patch.aadhaarPresent() ? patch.aadhaarNumber() : current.aadhaarNumber();
        String pan = patch.panPresent() ? patch.panNumber() : current.panNumber();
        String licence = patch.drivingLicencePresent() ? patch.drivingLicenceNumber() : current.drivingLicenceNumber();
        String registration = patch.registrationPresent()
                ? patch.registrationCertificateNumber()
                : current.registrationCertificateNumber();

        String problem = partnerProblem(patch.partnerTypePresent(), partnerType);
        if (problem == null) {
            problem = nameProblem(patch.namePresent(), name);
        }
        if (problem == null) {
            problem = whatsappProblem(patch.whatsappPresent(), whatsapp);
        }
        if (problem == null) {
            problem = emailProblem(patch.emailPresent(), email);
        }
        if (problem == null) {
            problem = aadhaarProblem(patch.aadhaarPresent(), aadhaar);
        }
        if (problem == null) {
            problem = panProblem(patch.panPresent(), pan);
        }
        if (problem == null) {
            problem = licenceProblem(patch.drivingLicencePresent(), licence, "Driving licence");
        }
        if (problem == null) {
            problem = licenceProblem(patch.registrationPresent(), registration, "Registration certificate");
        }

        Map<RiderDocumentSlot, Upload> documents = new EnumMap<>(RiderDocumentSlot.class);
        if (patch.documents() != null) {
            for (Map.Entry<RiderDocumentSlot, Upload> entry : patch.documents().entrySet()) {
                if (!present(entry.getValue())) {
                    continue;
                }
                String fileProblem = documentProblem(entry.getValue());
                if (fileProblem != null) {
                    return new Prepared(null, Map.of(), List.of(), false, fileProblem, null);
                }
                documents.put(entry.getKey(), entry.getValue());
            }
        }

        List<PhotoUpload> photos = List.of();
        if (patch.photos() != null && !patch.photos().isEmpty()) {
            String photoProblem = photosProblem(patch.photos());
            if (photoProblem != null) {
                return new Prepared(null, Map.of(), List.of(), false, photoProblem, null);
            }
            photos = List.copyOf(patch.photos());
        }

        if (problem != null) {
            return new Prepared(null, Map.of(), List.of(), false, problem, null);
        }

        Values values = new Values(
                partnerType,
                blankToNull(name),
                blankToNull(whatsapp) == null ? null : normalizeWhatsapp(whatsapp),
                blankToNull(email) == null ? null : email.trim(),
                blankToNull(aadhaar) == null ? null : normalizeAadhaar(aadhaar),
                blankToNull(pan) == null ? null : normalizePan(pan),
                blankToNull(licence) == null ? null : normalizeLicence(licence),
                blankToNull(registration) == null ? null : normalizeLicence(registration));
        boolean complete = complete(values, current.documents(), documents, current.photoCount(), photos.size());
        return new Prepared(values, documents, photos, complete, null, null);
    }

    public static String presenceProblem(boolean online, RiderVerificationStatus status) {
        if (!online) {
            return null;
        }
        if (status != RiderVerificationStatus.APPROVED) {
            return "Rider is not approved";
        }
        return null;
    }

    public static String reviewCommentProblem(boolean reject, String comment) {
        String stored = comment == null ? null : comment.trim();
        if (reject && (stored == null || stored.isBlank())) {
            return "A comment is required";
        }
        if (stored != null && stored.length() > COMMENT_MAX) {
            return "Comment is too long";
        }
        return null;
    }

    public static String media(String contentType) {
        if (contentType == null) {
            return "";
        }
        String base = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if ("image/jpg".equals(base)) {
            return "image/jpeg";
        }
        return base;
    }

    public static Current empty() {
        Map<RiderDocumentSlot, Boolean> documents = new EnumMap<>(RiderDocumentSlot.class);
        for (RiderDocumentSlot slot : RiderDocumentSlot.values()) {
            documents.put(slot, false);
        }
        return new Current(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                documents,
                0,
                RiderVerificationStatus.INCOMPLETE,
                false);
    }

    private static Patch emptyPatch() {
        return new Patch(
                null, false, null, false, null, false, null, false, null, false, null, false, null, false, null, false,
                Map.of(), List.of());
    }

    private static String lockedProblem(Current current, Patch patch) {
        if (filled(current.aadhaarNumber()) && patch.aadhaarPresent()) {
            return "Aadhaar number cannot be changed";
        }
        if (filled(current.panNumber()) && patch.panPresent()) {
            return "PAN number cannot be changed";
        }
        if (filled(current.drivingLicenceNumber()) && patch.drivingLicencePresent()) {
            return "Driving licence number cannot be changed";
        }
        if (filled(current.registrationCertificateNumber()) && patch.registrationPresent()) {
            return "Registration certificate number cannot be changed";
        }
        if (patch.documents() != null) {
            for (Map.Entry<RiderDocumentSlot, Upload> entry : patch.documents().entrySet()) {
                if (!present(entry.getValue())) {
                    continue;
                }
                if (Boolean.TRUE.equals(current.documents().get(entry.getKey()))) {
                    return "Document cannot be changed";
                }
            }
        }
        if (patch.photos() != null && !patch.photos().isEmpty() && current.photoCount() > 0) {
            return "Photos cannot be changed";
        }
        return null;
    }

    private static boolean complete(
            Values values,
            Map<RiderDocumentSlot, Boolean> existing,
            Map<RiderDocumentSlot, Upload> uploaded,
            int existingPhotos,
            int newPhotos) {
        if (values.partnerType() == null
                || !filled(values.name())
                || !filled(values.whatsappNumber())
                || !filled(values.email())
                || !filled(values.aadhaarNumber())
                || !filled(values.panNumber())
                || !filled(values.drivingLicenceNumber())
                || !filled(values.registrationCertificateNumber())) {
            return false;
        }
        for (RiderDocumentSlot slot : RiderDocumentSlot.values()) {
            if (!slot.required()) {
                continue;
            }
            boolean has = Boolean.TRUE.equals(existing.get(slot)) || uploaded.containsKey(slot);
            if (!has) {
                return false;
            }
        }
        int photos = existingPhotos > 0 ? existingPhotos : newPhotos;
        return photos >= PHOTO_MIN_COUNT && photos <= PHOTO_MAX_COUNT;
    }

    private static String partnerProblem(boolean present, RiderPartnerType value) {
        if (!present) {
            return null;
        }
        if (value == null) {
            return "Partner type is required";
        }
        return null;
    }

    private static String nameProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "Name is required";
        }
        if (value.trim().length() > NAME_MAX) {
            return "Name is too long";
        }
        return null;
    }

    private static String whatsappProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "WhatsApp number is required";
        }
        if (PhoneNumbers.normalize(value) == null) {
            return "WhatsApp number is not valid";
        }
        return null;
    }

    private static String emailProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "Email is required";
        }
        String trimmed = value.trim();
        if (trimmed.length() > EMAIL_MAX || !EMAIL.matcher(trimmed).matches()) {
            return "Email is not valid";
        }
        return null;
    }

    private static String aadhaarProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "Aadhaar number is required";
        }
        String digits = value.trim().replace(" ", "");
        if (!AADHAAR.matcher(digits).matches()) {
            return "Aadhaar number is not valid";
        }
        return null;
    }

    private static String panProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "PAN number is required";
        }
        String pan = value.trim().toUpperCase(Locale.ROOT);
        if (!PAN.matcher(pan).matches()) {
            return "PAN number is not valid";
        }
        return null;
    }

    private static String licenceProblem(boolean present, String value, String label) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return label + " number is required";
        }
        String trimmed = value.trim();
        if (!LICENCE.matcher(trimmed).matches()) {
            return label + " number is not valid";
        }
        return null;
    }

    private static String documentProblem(Upload upload) {
        if (!DOCUMENTS.contains(media(upload.contentType()))) {
            return "File type is not allowed";
        }
        if (upload.body().length > DOCUMENT_MAX) {
            return "File is too large";
        }
        return null;
    }

    private static String photosProblem(List<PhotoUpload> photos) {
        if (photos.size() < PHOTO_MIN_COUNT || photos.size() > PHOTO_MAX_COUNT) {
            return "Photos must be between 2 and 5";
        }
        for (PhotoUpload photo : photos) {
            if (!present(photo.file())) {
                return "Photo is required";
            }
            if (!PHOTOS.contains(media(photo.file().contentType()))) {
                return "File type is not allowed";
            }
            if (photo.file().body().length > PHOTO_MAX) {
                return "File is too large";
            }
            if (Double.isNaN(photo.latitude())
                    || photo.latitude() < -90
                    || photo.latitude() > 90
                    || Double.isNaN(photo.longitude())
                    || photo.longitude() < -180
                    || photo.longitude() > 180) {
                return "Photo location is not valid";
            }
        }
        return null;
    }

    private static boolean present(Upload upload) {
        return upload != null && upload.body() != null && upload.body().length > 0;
    }

    private static boolean filled(String value) {
        return value != null && !value.isBlank();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public static String normalizeAadhaar(String value) {
        return value == null ? null : value.trim().replace(" ", "");
    }

    public static String normalizePan(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizeLicence(String value) {
        return value == null ? null : value.trim();
    }

    public static String normalizeWhatsapp(String value) {
        return PhoneNumbers.normalize(value);
    }

    public static List<PhotoUpload> photos(List<Upload> files, List<Double> latitudes, List<Double> longitudes) {
        int fileCount = files == null ? 0 : files.size();
        int latCount = latitudes == null ? 0 : latitudes.size();
        int lngCount = longitudes == null ? 0 : longitudes.size();
        if (fileCount == 0 && latCount == 0 && lngCount == 0) {
            return List.of();
        }
        if (fileCount != latCount || fileCount != lngCount) {
            return null;
        }
        List<PhotoUpload> photos = new ArrayList<>();
        for (int index = 0; index < fileCount; index++) {
            photos.add(new PhotoUpload(files.get(index), latitudes.get(index), longitudes.get(index)));
        }
        return photos;
    }
}
