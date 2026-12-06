package in.medmate.pharmacy_server.riders;

import in.medmate.pharmacy_server.identity.phone.PhoneNumbers;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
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
    public static final int PHOTO_MIN_COUNT = 1;
    public static final int PHOTO_MAX_COUNT = 5;
    public static final int NAME_MAX = 120;
    public static final int EMAIL_MAX = 254;
    public static final int COMMENT_MAX = 2000;
    public static final int HOLDER_MAX = 80;

    private static final Set<String> DOCUMENTS = Set.of("image/jpeg", "image/png", "application/pdf");
    private static final Set<String> PHOTOS = Set.of("image/jpeg", "image/png");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern AADHAAR = Pattern.compile("^[0-9]{12}$");
    private static final Pattern PAN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
    private static final Pattern LICENCE = Pattern.compile("^[A-Za-z0-9/-]{5,30}$");
    private static final Pattern REFERRAL = Pattern.compile("^[A-Za-z0-9]{4,16}$");
    private static final Pattern ACCOUNT = Pattern.compile("^[0-9]{9,18}$");
    private static final Pattern IFSC = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern UPI = Pattern.compile("^[A-Za-z0-9._-]{2,256}@[A-Za-z]{2,64}$");
    private static final Pattern HOLDER = Pattern.compile("^[A-Za-z][A-Za-z .']{1,79}$");
    private static final DateTimeFormatter ISO_DATE =
            DateTimeFormatter.ISO_LOCAL_DATE.withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DMY =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private RiderRules() {}

    public record Upload(String fileName, String contentType, byte[] body) {}

    public record PhotoUpload(Upload file, double latitude, double longitude) {}

    public record OnboardingInput(
            String dateOfBirth,
            boolean datePresent,
            String emergencyPhone,
            boolean emergencyPresent,
            String referralCode,
            boolean referralPresent,
            String policeConsent,
            boolean policePresent,
            String payoutKind,
            boolean payoutPresent,
            String accountHolder,
            boolean holderPresent,
            String accountNumber,
            boolean accountPresent,
            String ifsc,
            boolean ifscPresent,
            String upiId,
            boolean upiPresent,
            String payoutAccepted,
            boolean acceptedPresent) {

        public static OnboardingInput none() {
            return new OnboardingInput(
                    null, false, null, false, null, false, null, false, null, false, null, false, null, false, null,
                    false, null, false, null, false);
        }
    }

    public record Onboarding(
            LocalDate dateOfBirth,
            String emergencyPhone,
            String referralCode,
            boolean policeConsent,
            String payoutKind,
            String accountHolder,
            String accountNumber,
            String ifsc,
            String upiId,
            boolean payoutAccepted) {

        public static Onboarding empty() {
            return new Onboarding(null, null, null, false, null, null, null, null, null, false);
        }
    }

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
            boolean online,
            Onboarding onboarding) {}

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
            List<PhotoUpload> photos,
            OnboardingInput onboarding) {}

    public record Values(
            RiderPartnerType partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber,
            Onboarding onboarding) {}

    public record Prepared(
            Values values,
            Map<RiderDocumentSlot, Upload> documents,
            List<PhotoUpload> photos,
            boolean complete,
            String problem,
            String conflict) {}

    public static Prepared prepare(Current current, Patch patch) {
        return prepare(current, patch, LocalDate.of(2026, 12, 4));
    }

    public static Prepared prepare(Current current, Patch patch, LocalDate today) {
        if (current == null) {
            current = empty();
        }
        if (patch == null) {
            patch = emptyPatch();
        }
        LocalDate asOf = today == null ? LocalDate.of(2026, 12, 4) : today;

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

        OnboardingInput onboardingInput = patch.onboarding() == null ? OnboardingInput.none() : patch.onboarding();
        Onboarding currentOnboarding = current.onboarding() == null ? Onboarding.empty() : current.onboarding();
        Onboarding onboarding = null;
        if (problem == null) {
            String onboardingProblem = onboardingProblem(onboardingInput, asOf);
            if (onboardingProblem != null) {
                return new Prepared(null, Map.of(), List.of(), false, onboardingProblem, null);
            }
            onboarding = mergeOnboarding(currentOnboarding, onboardingInput);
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
                blankToNull(registration) == null ? null : normalizeLicence(registration),
                onboarding);
        boolean complete = complete(values, current.documents(), documents, current.photoCount(), photos.size());
        return new Prepared(values, documents, photos, complete, null, null);
    }

    public static String presenceProblem(boolean online, RiderVerificationStatus status) {
        return presenceProblem(online, status, false);
    }

    public static String presenceProblem(boolean online, RiderVerificationStatus status, boolean activeOrder) {
        if (!online) {
            return activeOrder ? "Your ride is in progress" : null;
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
                false,
                Onboarding.empty());
    }

    private static Patch emptyPatch() {
        return new Patch(
                null,
                false,
                null,
                false,
                null,
                false,
                null,
                false,
                null,
                false,
                null,
                false,
                null,
                false,
                null,
                false,
                Map.of(),
                List.of(),
                OnboardingInput.none());
    }

    private static String lockedProblem(Current current, Patch patch) {
        if (current.status() == RiderVerificationStatus.INCOMPLETE) {
            return null;
        }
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
            Map<RiderDocumentSlot, Boolean> existingDocuments,
            Map<RiderDocumentSlot, Upload> incomingDocuments,
            int existingPhotos,
            int newPhotos) {
        Onboarding onboarding = values.onboarding() == null ? Onboarding.empty() : values.onboarding();
        if (!filled(values.name())
                || !filled(values.email())
                || onboarding.dateOfBirth() == null
                || !filled(onboarding.emergencyPhone())
                || !filled(values.aadhaarNumber())
                || !filled(values.panNumber())
                || !onboarding.policeConsent()
                || !onboarding.payoutAccepted()
                || !payoutReady(onboarding)
                || !documentsReady(existingDocuments, incomingDocuments)) {
            return false;
        }
        int photos = newPhotos > 0 ? newPhotos : existingPhotos;
        return photos >= PHOTO_MIN_COUNT && photos <= PHOTO_MAX_COUNT;
    }

    private static boolean documentsReady(
            Map<RiderDocumentSlot, Boolean> existingDocuments, Map<RiderDocumentSlot, Upload> incomingDocuments) {
        for (RiderDocumentSlot slot : RiderDocumentSlot.values()) {
            boolean onFile = existingDocuments != null && Boolean.TRUE.equals(existingDocuments.get(slot));
            boolean uploaded = incomingDocuments != null && incomingDocuments.containsKey(slot);
            if (!onFile && !uploaded) {
                return false;
            }
        }
        return true;
    }

    private static boolean payoutReady(Onboarding onboarding) {
        if ("bank".equals(onboarding.payoutKind())) {
            return filled(onboarding.accountHolder())
                    && filled(onboarding.accountNumber())
                    && filled(onboarding.ifsc());
        }
        if ("upi".equals(onboarding.payoutKind())) {
            return filled(onboarding.upiId());
        }
        return false;
    }

    private static String onboardingProblem(OnboardingInput input, LocalDate today) {
        String problem = dateProblem(input.datePresent(), input.dateOfBirth(), today);
        if (problem == null) {
            problem = emergencyProblem(input.emergencyPresent(), input.emergencyPhone());
        }
        if (problem == null) {
            problem = referralProblem(input.referralPresent(), input.referralCode());
        }
        if (problem == null) {
            problem = flagProblem(input.policePresent(), input.policeConsent(), "Police consent");
        }
        if (problem == null) {
            problem = payoutKindProblem(input.payoutPresent(), input.payoutKind());
        }
        if (problem == null && input.payoutPresent()) {
            String kind = normalizeKind(input.payoutKind());
            if ("bank".equals(kind)) {
                problem = holderProblem(input.accountHolder());
                if (problem == null) {
                    problem = accountProblem(input.accountNumber());
                }
                if (problem == null) {
                    problem = ifscProblem(input.ifsc());
                }
            } else if ("upi".equals(kind)) {
                problem = upiProblem(input.upiId());
            }
        }
        if (problem == null) {
            problem = flagProblem(input.acceptedPresent(), input.payoutAccepted(), "Payout confirmation");
        }
        return problem;
    }

    private static Onboarding mergeOnboarding(Onboarding current, OnboardingInput input) {
        LocalDate dob = input.datePresent() ? parseDob(input.dateOfBirth()) : current.dateOfBirth();
        String emergency =
                input.emergencyPresent() ? normalizeWhatsapp(input.emergencyPhone()) : current.emergencyPhone();
        String referral = input.referralPresent() ? normalizeReferral(input.referralCode()) : current.referralCode();
        boolean consent =
                input.policePresent() ? Boolean.TRUE.equals(flag(input.policeConsent())) : current.policeConsent();
        String kind = input.payoutPresent() ? normalizeKind(input.payoutKind()) : current.payoutKind();
        String holder = current.accountHolder();
        String account = current.accountNumber();
        String ifsc = current.ifsc();
        String upi = current.upiId();
        if (input.payoutPresent() && "bank".equals(kind)) {
            holder = normalizeHolder(input.accountHolder());
            account = digits(input.accountNumber());
            ifsc = normalizeIfsc(input.ifsc());
            upi = null;
        } else if (input.payoutPresent() && "upi".equals(kind)) {
            holder = null;
            account = null;
            ifsc = null;
            upi = normalizeUpi(input.upiId());
        }
        boolean accepted =
                input.acceptedPresent() ? Boolean.TRUE.equals(flag(input.payoutAccepted())) : current.payoutAccepted();
        return new Onboarding(dob, emergency, referral, consent, kind, holder, account, ifsc, upi, accepted);
    }

    private static String dateProblem(boolean present, String value, LocalDate today) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "Date of birth is required";
        }
        LocalDate dob = parseDob(value);
        if (dob == null || dob.isAfter(today)) {
            return "Date of birth is not valid";
        }
        if (ChronoUnit.YEARS.between(dob, today) < 18) {
            return "You must be 18 or older";
        }
        return null;
    }

    private static LocalDate parseDob(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            return LocalDate.parse(trimmed, ISO_DATE);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDate.parse(trimmed, DMY);
            } catch (DateTimeParseException again) {
                return null;
            }
        }
    }

    private static String emergencyProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return "Emergency contact is required";
        }
        if (PhoneNumbers.normalize(value) == null) {
            return "Emergency contact is not valid";
        }
        return null;
    }

    private static String referralProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (value == null || value.isBlank()) {
            return null;
        }
        if (!REFERRAL.matcher(value.trim()).matches()) {
            return "Referral code is not valid";
        }
        return null;
    }

    private static String flagProblem(boolean present, String value, String label) {
        if (!present) {
            return null;
        }
        if (flag(value) == null) {
            return label + " is not valid";
        }
        return null;
    }

    private static Boolean flag(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(normalized)) {
            return Boolean.TRUE;
        }
        if ("false".equals(normalized)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static String payoutKindProblem(boolean present, String value) {
        if (!present) {
            return null;
        }
        if (normalizeKind(value) == null) {
            return "Payout method is not valid";
        }
        return null;
    }

    private static String normalizeKind(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String kind = value.trim().toLowerCase(Locale.ROOT);
        if ("bank".equals(kind) || "upi".equals(kind)) {
            return kind;
        }
        return null;
    }

    private static String holderProblem(String value) {
        if (value == null || value.isBlank()) {
            return "Account holder is required";
        }
        String trimmed = value.trim();
        if (trimmed.length() > HOLDER_MAX || !HOLDER.matcher(trimmed).matches()) {
            return "Account holder is not valid";
        }
        return null;
    }

    private static String accountProblem(String value) {
        if (value == null || digits(value) == null) {
            return "Account number is not valid";
        }
        return null;
    }

    private static String ifscProblem(String value) {
        if (value == null || normalizeIfsc(value) == null) {
            return "IFSC is not valid";
        }
        return null;
    }

    private static String upiProblem(String value) {
        if (value == null || normalizeUpi(value) == null) {
            return "UPI ID is not valid";
        }
        return null;
    }

    private static String normalizeReferral(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeHolder(String value) {
        return value == null ? null : value.trim();
    }

    private static String digits(String value) {
        if (value == null) {
            return null;
        }
        String numbers = value.trim().replace(" ", "");
        return ACCOUNT.matcher(numbers).matches() ? numbers : null;
    }

    private static String normalizeIfsc(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String ifsc = value.trim().toUpperCase(Locale.ROOT);
        return IFSC.matcher(ifsc).matches() ? ifsc : null;
    }

    private static String normalizeUpi(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String upi = value.trim();
        return UPI.matcher(upi).matches() ? upi : null;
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
            return "Photos must be between " + PHOTO_MIN_COUNT + " and " + PHOTO_MAX_COUNT;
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
