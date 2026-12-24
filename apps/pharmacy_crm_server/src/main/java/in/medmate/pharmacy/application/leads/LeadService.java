package in.medmate.pharmacy.application.leads;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.leads.LeadRules;
import in.medmate.pharmacy.domain.leads.WebsiteLead;
import in.medmate.pharmacy.persistence.leads.WebsiteLeadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadService {

  private final WebsiteLeadRepository leads;
  private final AppClock clock;
  private final StaffAudit audit;
  private final int maxPosts;
  private final Duration window;

  public LeadService(
      WebsiteLeadRepository leads,
      AppClock clock,
      StaffAudit audit,
      @Value("${app.leads.rate-limit.max:30}") int maxPosts,
      @Value("${app.leads.rate-limit.window:1h}") Duration window) {
    this.leads = leads;
    this.clock = clock;
    this.audit = audit;
    this.maxPosts = maxPosts;
    this.window = window;
  }

  @Transactional
  public Optional<LeadBody> create(Map<String, Object> body, String clientIp) {
    LeadRules.Draft draft = check(() -> LeadRules.parse(body));
    if (draft == null) {
      return Optional.empty();
    }
    String ip = clientIp == null || clientIp.isBlank() ? "" : clientIp.trim();
    Instant now = clock.instant();
    // shortcut: concurrent posts can both pass this count, upgrade if one address must be a hard
    // cap
    long recent = leads.countByClientIpAndCreatedAtGreaterThanEqual(ip, now.minus(window));
    if (recent >= maxPosts) {
      throw ApiException.tooManyRequests(LeadRules.RATE);
    }
    WebsiteLead saved = leads.save(WebsiteLead.create(draft, ip, now));
    return Optional.of(new LeadBody(detail(saved)));
  }

  public LeadList list(String pageRaw, String sizeRaw, String status, String site, String type) {
    requireStaff();
    LeadRules.Page page = check(() -> LeadRules.page(pageRaw, sizeRaw));
    String statusFilter = check(() -> LeadRules.filterStatus(status));
    String siteFilter = check(() -> LeadRules.filterSite(site));
    String typeFilter = check(() -> LeadRules.filterForm(type));
    // New leads are a queue: the one that waits longest comes first.
    Sort.Direction order = "new".equals(statusFilter) ? Sort.Direction.ASC : Sort.Direction.DESC;
    org.springframework.data.domain.Page<WebsiteLead> found =
        leads.search(
            statusFilter,
            siteFilter,
            typeFilter,
            PageRequest.of(page.page() - 1, page.size(), Sort.by(order, "createdAt", "id")));
    return new LeadList(
        found.getContent().stream().map(LeadService::summary).toList(),
        page.page(),
        page.size(),
        found.getTotalElements());
  }

  public LeadBody read(UUID id) {
    requireStaff();
    return new LeadBody(detail(find(id)));
  }

  @Transactional
  public LeadBody mark(UUID id, Map<String, Object> body) {
    Principal principal = requireStaff();
    String status = check(() -> LeadRules.nextStatus(body));
    WebsiteLead lead =
        leads.lockById(id).orElseThrow(() -> ApiException.notFound(LeadRules.MISSING));
    audit.write(AuditEntry.of("lead.stage", "lead", id).change("status", lead.getStatus(), status));
    lead.mark(status, principal.accountId(), clock.instant());
    return new LeadBody(detail(leads.save(lead)));
  }

  private WebsiteLead find(UUID id) {
    return leads.findById(id).orElseThrow(() -> ApiException.notFound(LeadRules.MISSING));
  }

  private Principal requireStaff() {
    Principal principal = CurrentPrincipal.require();
    if (!StaffRight.LEADS_ACT.allows(principal)) {
      throw ApiException.forbidden(LeadRules.FORBIDDEN);
    }
    return principal;
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (LeadRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static Detail detail(WebsiteLead lead) {
    return new Detail(
        lead.getId(),
        lead.getSite(),
        lead.getFormType(),
        lead.getStatus(),
        lead.getCreatedAt(),
        lead.getName(),
        lead.getPhone(),
        lead.getEmail(),
        lead.getPharmacyName(),
        lead.getCityPincode(),
        lead.getArea(),
        lead.getCity(),
        lead.getPreferredTime(),
        lead.getMonthlySales(),
        lead.getSubject(),
        lead.getMessage(),
        lead.getSource(),
        lead.getNotes(),
        lead.getPlan(),
        lead.getConsent(),
        lead.getMarkedBy(),
        lead.getMarkedAt());
  }

  private static Summary summary(WebsiteLead lead) {
    return new Summary(
        lead.getId(),
        lead.getSite(),
        lead.getFormType(),
        lead.getStatus(),
        lead.getName(),
        lead.getPhone(),
        lead.getEmail(),
        lead.getCreatedAt());
  }

  public record Detail(
      UUID id,
      String site,
      String type,
      String status,
      Instant createdAt,
      String name,
      String phone,
      String email,
      String pharmacyName,
      String cityPincode,
      String area,
      String city,
      String preferredTime,
      String monthlySales,
      String subject,
      String message,
      String source,
      String notes,
      String plan,
      Boolean consent,
      UUID markedBy,
      Instant markedAt) {}

  public record Summary(
      UUID id,
      String site,
      String type,
      String status,
      String name,
      String phone,
      String email,
      Instant createdAt) {}

  public record LeadBody(Detail lead) {}

  public record LeadList(List<Summary> leads, int page, int size, long total) {}
}
