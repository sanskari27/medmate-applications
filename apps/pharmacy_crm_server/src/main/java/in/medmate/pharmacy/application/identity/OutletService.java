package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.AccountViews.DocumentLink;
import in.medmate.pharmacy.application.identity.AccountViews.ExtraView;
import in.medmate.pharmacy.application.identity.AccountViews.HourView;
import in.medmate.pharmacy.application.identity.AccountViews.Rejection;
import in.medmate.pharmacy.application.identity.UploadSwap.Plan;
import in.medmate.pharmacy.application.identity.UploadSwap.Staged;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.Pharmacy.InvoiceDraft;
import in.medmate.pharmacy.domain.identity.Pharmacy.OutletDraft;
import in.medmate.pharmacy.domain.identity.PharmacyChecks;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.ApplicationInput;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Bytes;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.DayHours;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.InvoiceInput;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Licences;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Preserved;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.ProfileInput;
import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyHourRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.text.Masked;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class OutletService {

  public record FilePart(String contentType, byte[] body) {}

  public record ApplicationForm(
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String pharmacyType,
      String gstin,
      FilePart gst,
      String pan,
      FilePart panCard,
      String drugLicenceNo,
      FilePart drugLicence,
      String fssaiNo,
      FilePart fssai,
      String tradeLicenceNo,
      FilePart tradeLicence,
      Boolean enableTds,
      Boolean enableTcs,
      String pharmacistName,
      FilePart pharmacistCertificate,
      String invoicePrefix,
      FilePart signature,
      String terms,
      Boolean acceptOnlineOrders,
      Boolean selfOrderKiosk,
      Boolean eInvoicing,
      Boolean looseSelling,
      Boolean lowStockAlerts,
      FilePart logo,
      String phone,
      String openingHours) {}

  public record ProfileForm(
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String gstin,
      FilePart gst,
      String pan,
      FilePart panCard,
      String drugLicenceNo,
      FilePart drugLicence,
      String fssaiNo,
      FilePart fssai,
      String tradeLicenceNo,
      FilePart tradeLicence,
      Boolean enableTds,
      Boolean enableTcs,
      Boolean eInvoicing,
      String pharmacistName,
      FilePart pharmacistCertificate,
      FilePart logo,
      FilePart banner,
      String phone,
      String openingHours,
      String extraDetails,
      boolean removeLogo,
      boolean removeBanner) {}

  public record InvoiceForm(
      String template,
      String accent,
      String title,
      String prefix,
      String signatory,
      String bankLine,
      Boolean showBank,
      String terms,
      Boolean showLogo,
      Boolean showStamp,
      FilePart logo,
      FilePart signature) {}

  public record Verification(
      UUID pharmacyId, String status, Rejection rejection, boolean pinSetupRequired) {}

  public record ApplicationDetail(
      UUID pharmacyId,
      String status,
      Rejection rejection,
      String phone,
      String name,
      String tagline,
      String email,
      String address,
      String city,
      String state,
      String pincode,
      Double latitude,
      Double longitude,
      List<String> businessTypes,
      String industry,
      String registrationType,
      String pharmacyType,
      String gstin,
      String pan,
      String drugLicenceNo,
      String fssaiNo,
      String tradeLicenceNo,
      boolean enableTds,
      boolean enableTcs,
      String pharmacistName,
      String invoicePrefix,
      String terms,
      boolean acceptOnlineOrders,
      boolean selfOrderKiosk,
      boolean eInvoicing,
      boolean looseSelling,
      boolean lowStockAlerts,
      java.time.Instant submittedAt,
      List<ExtraView> extraDetails,
      List<HourView> openingHours,
      List<DocumentLink> documents) {

    /** The numbers are masked, and a file opens only through the route that logs the view. */
    ApplicationDetail forStaff(String status) {
      return new ApplicationDetail(
          pharmacyId,
          status,
          rejection,
          phone,
          name,
          tagline,
          email,
          address,
          city,
          state,
          pincode,
          latitude,
          longitude,
          businessTypes,
          industry,
          registrationType,
          pharmacyType,
          Masked.tail(gstin),
          Masked.tail(pan),
          Masked.tail(drugLicenceNo),
          Masked.tail(fssaiNo),
          Masked.tail(tradeLicenceNo),
          enableTds,
          enableTcs,
          pharmacistName,
          invoicePrefix,
          terms,
          acceptOnlineOrders,
          selfOrderKiosk,
          eInvoicing,
          looseSelling,
          lowStockAlerts,
          submittedAt,
          extraDetails,
          openingHours,
          documents.stream()
              .map(
                  file ->
                      new DocumentLink(
                          file.slot(),
                          file.contentType(),
                          "/pharmacies/" + pharmacyId + "/documents/" + file.slot()))
              .toList());
    }
  }

  public record InvoicePharmacy(
      String name,
      String address,
      String phone,
      String email,
      String gstin,
      String drugLicenceNo,
      String pharmacistName) {}

  public record InvoiceView(
      String template,
      String accent,
      String title,
      String prefix,
      String signatory,
      String bankLine,
      boolean showBank,
      String terms,
      boolean showLogo,
      boolean showStamp,
      String logo,
      String signature,
      InvoicePharmacy pharmacy) {}

  public record InvoiceSaved(
      String template,
      String accent,
      String title,
      String prefix,
      String signatory,
      String bankLine,
      boolean showBank,
      String terms,
      boolean showLogo,
      boolean showStamp,
      String logo,
      String signature,
      String status,
      Rejection rejection,
      boolean pinSetupRequired) {}

  public record Download(byte[] body, String contentType) {}

  private final AccountRepository accounts;
  private final PharmacyRepository pharmacies;
  private final PharmacyDocumentRepository documents;
  private final PharmacyHourRepository hours;
  private final PinCredentialRepository pins;
  private final OutletCommits commits;
  private final UploadSwap swap;
  private final DocumentStore store;
  private final AccountViews views;
  private final AppClock clock;
  private final HealthAccessLog access;

  public OutletService(
      AccountRepository accounts,
      PharmacyRepository pharmacies,
      PharmacyDocumentRepository documents,
      PharmacyHourRepository hours,
      PinCredentialRepository pins,
      OutletCommits commits,
      UploadSwap swap,
      DocumentStore store,
      AccountViews views,
      AppClock clock,
      HealthAccessLog access) {
    this.accounts = accounts;
    this.pharmacies = pharmacies;
    this.documents = documents;
    this.hours = hours;
    this.pins = pins;
    this.commits = commits;
    this.swap = swap;
    this.store = store;
    this.views = views;
    this.clock = clock;
    this.access = access;
  }

  public Verification submit(Principal principal, ApplicationForm form) {
    Pharmacy pharmacy = owned(principal, "Only the pharmacy owner can submit");
    Account account = account(principal);
    List<DayHours> opening = hours(form.openingHours());
    Set<String> stored = slots(pharmacy.getId());
    ApplicationInput input = applicationInput(form, opening);
    String problem = PharmacyChecks.applicationProblem(input, account.getPhone(), stored);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    List<Staged> staged =
        swap.stage(pharmacy.getId(), plans(pharmacy.getId(), applicationPlans(form)));
    commits.saveSubmission(pharmacy.getId(), draft(input, "[]"), opening, staged, clock.instant());
    swap.deletePrevious(previousKeys(staged));
    return verification(pharmacies.findById(pharmacy.getId()).orElseThrow(), account.getId());
  }

  public ApplicationDetail application(Principal principal) {
    Pharmacy pharmacy = owned(principal, "Only the pharmacy owner can read the application");
    return detail(pharmacy, account(principal).getPhone());
  }

  public Verification verification(Principal principal) {
    if (principal.kind() != AccountKind.PHARMACY_OWNER
        && principal.kind() != AccountKind.PHARMACY_STAFF) {
      throw ApiException.forbidden("Verification is for a pharmacy account");
    }
    if (principal.pharmacyId() == null) {
      throw ApiException.forbidden("Verification is for a pharmacy account");
    }
    Pharmacy pharmacy =
        pharmacies
            .findById(principal.pharmacyId())
            .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
    return verification(pharmacy, pharmacy.getOwnerAccountId());
  }

  public Verification updateProfile(Principal principal, ProfileForm form) {
    Pharmacy pharmacy = owned(principal, "Only the pharmacy owner can update the profile");
    if (!"approved".equals(pharmacy.getVerificationStatus())) {
      throw ApiException.conflict("Profile can only be changed while the pharmacy is approved");
    }
    Account account = account(principal);
    var extras = PharmacyChecks.readExtras(form.extraDetails());
    if (extras.error() != null) {
      throw ApiException.badRequest(extras.error());
    }
    List<DayHours> opening = hours(form.openingHours());
    Set<String> stored = slots(pharmacy.getId());
    ProfileInput input = profileInput(form, extras.value(), opening);
    Preserved preserved =
        new Preserved(
            pharmacy.getPharmacyType(),
            pharmacy.getInvoicePrefix(),
            pharmacy.isAcceptOnlineOrders(),
            pharmacy.isSelfOrderKiosk(),
            pharmacy.isLooseSelling());
    String problem = PharmacyChecks.profileProblem(input, account.getPhone(), stored, preserved);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    boolean reopen =
        PharmacyChecks.needsReview(
            new Licences(
                pharmacy.getGstin(),
                pharmacy.getPan(),
                pharmacy.getDrugLicenceNo(),
                pharmacy.getFssaiNo(),
                pharmacy.getTradeLicenceNo(),
                pharmacy.getPharmacistName()),
            input);
    List<String> removed = new ArrayList<>();
    if (form.removeLogo() && !present(form.logo())) {
      removed.add("logo");
    }
    if (form.removeBanner() && !present(form.banner())) {
      removed.add("banner");
    }
    List<String> removedKeys = new ArrayList<>();
    for (String slot : removed) {
      documents
          .findByPharmacyIdAndSlot(pharmacy.getId(), slot)
          .ifPresent(document -> removedKeys.add(document.getObjectKey()));
    }
    List<Staged> staged = swap.stage(pharmacy.getId(), plans(pharmacy.getId(), profilePlans(form)));
    commits.saveProfile(
        pharmacy.getId(),
        profileDraft(input, pharmacy),
        form.openingHours() == null || form.openingHours().isBlank() ? null : opening,
        staged,
        removed,
        reopen,
        clock.instant());
    List<String> stale = new ArrayList<>(previousKeys(staged));
    stale.addAll(removedKeys);
    swap.deletePrevious(stale);
    return verification(pharmacies.findById(pharmacy.getId()).orElseThrow(), account.getId());
  }

  public InvoiceView invoice(Principal principal) {
    if (!AccessPolicy.pharmacy(principal, principal.pharmacyId(), "invoice-settings:read")) {
      throw ApiException.forbidden("Invoice settings cannot be read");
    }
    Pharmacy pharmacy =
        pharmacies
            .findById(principal.pharmacyId())
            .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
    Account owner =
        accounts
            .findById(pharmacy.getOwnerAccountId())
            .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
    return invoiceView(pharmacy, owner.getPhone());
  }

  public InvoiceSaved updateInvoice(Principal principal, InvoiceForm form) {
    if (!AccessPolicy.pharmacy(principal, principal.pharmacyId(), "invoice-settings:update")) {
      throw ApiException.forbidden("Invoice settings cannot be updated");
    }
    Pharmacy pharmacy =
        pharmacies
            .findById(principal.pharmacyId())
            .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
    boolean signatureStored = slots(pharmacy.getId()).contains("signature");
    InvoiceInput input = invoiceInput(form);
    String problem = PharmacyChecks.invoiceProblem(input, signatureStored);
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    boolean reopen = PharmacyChecks.signatureReplaced(input);
    List<Staged> staged = swap.stage(pharmacy.getId(), plans(pharmacy.getId(), invoicePlans(form)));
    String terms = input.terms() == null ? "" : input.terms().trim();
    String bank = input.bankLine() == null ? "" : input.bankLine().trim();
    commits.saveInvoice(
        pharmacy.getId(),
        new InvoiceDraft(
            input.template(),
            input.accent().trim(),
            input.title().trim(),
            input.prefix().trim(),
            input.signatory().trim(),
            bank,
            Boolean.TRUE.equals(input.showBank()),
            terms,
            Boolean.TRUE.equals(input.showLogo()),
            Boolean.TRUE.equals(input.showStamp())),
        staged,
        reopen,
        clock.instant());
    swap.deletePrevious(previousKeys(staged));
    Pharmacy fresh = pharmacies.findById(pharmacy.getId()).orElseThrow();
    return invoiceSaved(fresh);
  }

  public Download download(Principal principal, UUID pharmacyId, String slot) {
    if (!PharmacyChecks.SLOTS.contains(slot)) {
      throw ApiException.badRequest("Document is not recognised");
    }
    access.guard(
        HealthAccess.PHARMACY_DOCUMENT,
        null,
        pharmacyId.toString(),
        slot,
        () -> {
          if (!AccessPolicy.documentReader(principal, pharmacyId)) {
            throw ApiException.forbidden("Document is not available");
          }
          return principal;
        });
    PharmacyDocument document =
        documents
            .findByPharmacyIdAndSlot(pharmacyId, slot)
            .orElseThrow(() -> ApiException.notFound("Document was not found"));
    byte[] body =
        store
            .get(document.getObjectKey())
            .orElseThrow(() -> ApiException.notFound("Document was not found"));
    access.viewed(
        HealthAccess.PHARMACY_DOCUMENT,
        pharmacies.findById(pharmacyId).map(Pharmacy::getOwnerAccountId).orElse(null),
        pharmacyId.toString(),
        slot,
        null);
    return new Download(body, document.getContentType());
  }

  private InvoiceSaved invoiceSaved(Pharmacy pharmacy) {
    InvoiceView view = invoiceView(pharmacy, "");
    return new InvoiceSaved(
        view.template(),
        view.accent(),
        view.title(),
        view.prefix(),
        view.signatory(),
        view.bankLine(),
        view.showBank(),
        view.terms(),
        view.showLogo(),
        view.showStamp(),
        view.logo(),
        view.signature(),
        pharmacy.getVerificationStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        AccountViews.pinSetupRequired(
            AccountKind.PHARMACY_OWNER,
            pharmacy.getVerificationStatus(),
            pins.findById(pharmacy.getOwnerAccountId()).isPresent()));
  }

  private InvoiceView invoiceView(Pharmacy pharmacy, String phone) {
    List<PharmacyDocument> files = documents.findByPharmacyId(pharmacy.getId());
    return new InvoiceView(
        pharmacy.getInvoiceTemplate(),
        pharmacy.getInvoiceAccent(),
        pharmacy.getInvoiceTitle(),
        pharmacy.getInvoicePrefix(),
        pharmacy.getInvoiceSignatory(),
        empty(pharmacy.getInvoiceBankLine()),
        pharmacy.isInvoiceShowBank(),
        empty(pharmacy.getTerms()),
        pharmacy.isInvoiceShowLogo(),
        pharmacy.isInvoiceShowStamp(),
        fileUrl(files, "logo"),
        fileUrl(files, "signature"),
        new InvoicePharmacy(
            pharmacy.getName(),
            views.joinedAddress(pharmacy),
            phone,
            pharmacy.getEmail(),
            pharmacy.getGstin(),
            pharmacy.getDrugLicenceNo(),
            pharmacy.getPharmacistName()));
  }

  private ApplicationDetail detail(Pharmacy pharmacy, String phone) {
    return new ApplicationDetail(
        pharmacy.getId(),
        pharmacy.getVerificationStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        phone,
        pharmacy.getName(),
        pharmacy.getTagline(),
        pharmacy.getEmail(),
        pharmacy.getAddress(),
        pharmacy.getCity(),
        pharmacy.getState(),
        pharmacy.getPincode(),
        pharmacy.getLatitude(),
        pharmacy.getLongitude(),
        views.strings(pharmacy.getBusinessTypes()),
        pharmacy.getIndustry(),
        pharmacy.getRegistrationType(),
        pharmacy.getPharmacyType(),
        pharmacy.getGstin(),
        pharmacy.getPan(),
        pharmacy.getDrugLicenceNo(),
        pharmacy.getFssaiNo(),
        pharmacy.getTradeLicenceNo(),
        pharmacy.isEnableTds(),
        pharmacy.isEnableTcs(),
        pharmacy.getPharmacistName(),
        pharmacy.getInvoicePrefix(),
        pharmacy.getTerms(),
        pharmacy.isAcceptOnlineOrders(),
        pharmacy.isSelfOrderKiosk(),
        pharmacy.isEInvoicing(),
        pharmacy.isLooseSelling(),
        pharmacy.isLowStockAlerts(),
        pharmacy.getSubmittedAt(),
        views.extras(pharmacy.getExtraDetails()),
        views.hours(hours.findByPharmacyId(pharmacy.getId())),
        links(pharmacy.getId()));
  }

  private List<DocumentLink> links(UUID pharmacyId) {
    return documents.findByPharmacyId(pharmacyId).stream()
        .map(
            document ->
                new DocumentLink(
                    document.getSlot(),
                    document.getContentType(),
                    store.url(document.getObjectKey())))
        .toList();
  }

  private Verification verification(Pharmacy pharmacy, UUID ownerId) {
    return new Verification(
        pharmacy.getId(),
        pharmacy.getVerificationStatus(),
        AccountViews.rejection(pharmacy.getVerificationStatus(), pharmacy),
        AccountViews.pinSetupRequired(
            AccountKind.PHARMACY_OWNER,
            pharmacy.getVerificationStatus(),
            pins.findById(ownerId).isPresent()));
  }

  private static List<String> previousKeys(List<Staged> staged) {
    List<String> keys = new ArrayList<>();
    for (Staged file : staged) {
      if (file.previousKey() != null) {
        keys.add(file.previousKey());
      }
    }
    return keys;
  }

  private List<Plan> plans(UUID pharmacyId, List<Plan> incoming) {
    List<Plan> plans = new ArrayList<>();
    for (Plan plan : incoming) {
      if (plan.body() == null || plan.body().length == 0) {
        continue;
      }
      String previous =
          documents
              .findByPharmacyIdAndSlot(pharmacyId, plan.slot())
              .map(PharmacyDocument::getObjectKey)
              .orElse(null);
      plans.add(new Plan(plan.slot(), plan.contentType(), plan.body(), previous));
    }
    return plans;
  }

  private OutletDraft draft(ApplicationInput input, String extras) {
    return new OutletDraft(
        input.name().trim(),
        PharmacyChecks.trimToNull(input.tagline()),
        PharmacyChecks.lowerEmail(input.email()),
        input.address().trim(),
        input.city().trim(),
        input.state(),
        input.pincode().trim(),
        input.latitude(),
        input.longitude(),
        PharmacyChecks.businessTypesJson(input.businessTypes()),
        input.industry(),
        input.registrationType(),
        input.pharmacyType(),
        PharmacyChecks.upper(input.gstin()),
        PharmacyChecks.upper(input.pan()),
        input.drugLicenceNo().trim(),
        input.fssaiNo().trim(),
        input.tradeLicenceNo().trim(),
        PharmacyChecks.flag(input.enableTds()),
        PharmacyChecks.flag(input.enableTcs()),
        input.pharmacistName().trim(),
        input.invoicePrefix().trim(),
        PharmacyChecks.trimToNull(input.terms()),
        PharmacyChecks.flag(input.acceptOnlineOrders()),
        PharmacyChecks.flag(input.selfOrderKiosk()),
        PharmacyChecks.flag(input.eInvoicing()),
        PharmacyChecks.flag(input.looseSelling()),
        extras);
  }

  private OutletDraft profileDraft(ProfileInput input, Pharmacy pharmacy) {
    ApplicationInput as =
        new ApplicationInput(
            input.name(),
            input.tagline(),
            input.email(),
            input.address(),
            input.city(),
            input.state(),
            input.pincode(),
            input.latitude(),
            input.longitude(),
            input.businessTypes(),
            input.industry(),
            input.registrationType(),
            pharmacy.getPharmacyType(),
            input.gstin(),
            input.gst(),
            input.pan(),
            input.panCard(),
            input.drugLicenceNo(),
            input.drugLicence(),
            input.fssaiNo(),
            input.fssai(),
            input.tradeLicenceNo(),
            input.tradeLicence(),
            input.enableTds(),
            input.enableTcs(),
            input.pharmacistName(),
            input.pharmacistCertificate(),
            pharmacy.getInvoicePrefix(),
            null,
            pharmacy.getTerms(),
            pharmacy.isAcceptOnlineOrders(),
            pharmacy.isSelfOrderKiosk(),
            input.eInvoicing(),
            pharmacy.isLooseSelling(),
            null,
            input.logo(),
            input.submittedPhone(),
            input.openingHours());
    OutletDraft written = draft(as, PharmacyChecks.extrasJson(input.extraDetails()));
    return written;
  }

  private List<DayHours> hours(String raw) {
    var parsed = PharmacyChecks.readHours(raw);
    if (parsed.error() != null) {
      throw ApiException.badRequest(parsed.error());
    }
    return parsed.value();
  }

  private String fileUrl(List<PharmacyDocument> files, String slot) {
    for (PharmacyDocument file : files) {
      if (slot.equals(file.getSlot())) {
        return store.url(file.getObjectKey());
      }
    }
    return null;
  }

  private Set<String> slots(UUID pharmacyId) {
    return documents.findByPharmacyId(pharmacyId).stream()
        .map(PharmacyDocument::getSlot)
        .collect(Collectors.toSet());
  }

  private Pharmacy owned(Principal principal, String message) {
    if (principal.kind() != AccountKind.PHARMACY_OWNER) {
      throw ApiException.forbidden(message);
    }
    return pharmacies
        .findByOwnerAccountId(principal.accountId())
        .orElseThrow(() -> ApiException.notFound("Pharmacy was not found"));
  }

  private Account account(Principal principal) {
    return accounts
        .findById(principal.accountId())
        .orElseThrow(() -> ApiException.unauthorized("Session was not accepted."));
  }

  private static ApplicationInput applicationInput(ApplicationForm form, List<DayHours> opening) {
    return new ApplicationInput(
        form.name(),
        form.tagline(),
        form.email(),
        form.address(),
        form.city(),
        form.state(),
        form.pincode(),
        form.latitude(),
        form.longitude(),
        form.businessTypes(),
        form.industry(),
        form.registrationType(),
        form.pharmacyType(),
        form.gstin(),
        bytes(form.gst()),
        form.pan(),
        bytes(form.panCard()),
        form.drugLicenceNo(),
        bytes(form.drugLicence()),
        form.fssaiNo(),
        bytes(form.fssai()),
        form.tradeLicenceNo(),
        bytes(form.tradeLicence()),
        form.enableTds(),
        form.enableTcs(),
        form.pharmacistName(),
        bytes(form.pharmacistCertificate()),
        form.invoicePrefix(),
        bytes(form.signature()),
        form.terms(),
        form.acceptOnlineOrders(),
        form.selfOrderKiosk(),
        form.eInvoicing(),
        form.looseSelling(),
        form.lowStockAlerts(),
        bytes(form.logo()),
        form.phone(),
        opening);
  }

  private static ProfileInput profileInput(
      ProfileForm form, List<PharmacyChecks.Extra> extras, List<DayHours> opening) {
    return new ProfileInput(
        form.name(),
        form.tagline(),
        form.email(),
        form.address(),
        form.city(),
        form.state(),
        form.pincode(),
        form.latitude(),
        form.longitude(),
        form.businessTypes(),
        form.industry(),
        form.registrationType(),
        form.gstin(),
        bytes(form.gst()),
        form.pan(),
        bytes(form.panCard()),
        form.drugLicenceNo(),
        bytes(form.drugLicence()),
        form.fssaiNo(),
        bytes(form.fssai()),
        form.tradeLicenceNo(),
        bytes(form.tradeLicence()),
        form.enableTds(),
        form.enableTcs(),
        form.eInvoicing(),
        form.pharmacistName(),
        bytes(form.pharmacistCertificate()),
        bytes(form.logo()),
        bytes(form.banner()),
        form.phone(),
        extras,
        opening);
  }

  private static InvoiceInput invoiceInput(InvoiceForm form) {
    return new InvoiceInput(
        form.template(),
        form.accent(),
        form.title(),
        form.prefix(),
        form.signatory(),
        form.bankLine(),
        form.showBank(),
        form.terms(),
        form.showLogo(),
        form.showStamp(),
        bytes(form.logo()),
        bytes(form.signature()));
  }

  private static List<Plan> applicationPlans(ApplicationForm form) {
    return List.of(
        plan("gst", form.gst()),
        plan("pan", form.panCard()),
        plan("drug-licence", form.drugLicence()),
        plan("fssai", form.fssai()),
        plan("trade-licence", form.tradeLicence()),
        plan("pharmacist-certificate", form.pharmacistCertificate()),
        plan("signature", form.signature()),
        plan("logo", form.logo()));
  }

  private static List<Plan> profilePlans(ProfileForm form) {
    return List.of(
        plan("gst", form.gst()),
        plan("pan", form.panCard()),
        plan("drug-licence", form.drugLicence()),
        plan("fssai", form.fssai()),
        plan("trade-licence", form.tradeLicence()),
        plan("pharmacist-certificate", form.pharmacistCertificate()),
        plan("logo", form.logo()),
        plan("banner", form.banner()));
  }

  private static List<Plan> invoicePlans(InvoiceForm form) {
    return List.of(plan("logo", form.logo()), plan("signature", form.signature()));
  }

  private static Plan plan(String slot, FilePart file) {
    if (file == null) {
      return new Plan(slot, null, null, null);
    }
    return new Plan(slot, file.contentType(), file.body(), null);
  }

  private static Bytes bytes(FilePart file) {
    if (file == null || file.body() == null || file.body().length == 0) {
      return null;
    }
    return new Bytes(file.contentType(), file.body());
  }

  private static boolean present(FilePart file) {
    return file != null && file.body() != null && file.body().length > 0;
  }

  private static String empty(String value) {
    return value == null ? "" : value;
  }
}
