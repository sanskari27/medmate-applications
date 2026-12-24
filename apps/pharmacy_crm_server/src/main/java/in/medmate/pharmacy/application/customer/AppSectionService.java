package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.customer.AppSection;
import in.medmate.pharmacy.domain.customer.AppSectionCategory;
import in.medmate.pharmacy.domain.customer.AppSectionImage;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.SectionRules;
import in.medmate.pharmacy.domain.customer.SectionRules.CategoryDraft;
import in.medmate.pharmacy.domain.customer.SectionRules.Draft;
import in.medmate.pharmacy.domain.customer.SectionRules.ImageDraft;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.customer.AppSectionCategoryRepository;
import in.medmate.pharmacy.persistence.customer.AppSectionImageRepository;
import in.medmate.pharmacy.persistence.customer.AppSectionRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppSectionService {

  private final AppSectionRepository sections;
  private final AppSectionCategoryRepository categories;
  private final AppSectionImageRepository images;
  private final AppClock clock;
  private final StaffAudit audit;

  public AppSectionService(
      AppSectionRepository sections,
      AppSectionCategoryRepository categories,
      AppSectionImageRepository images,
      AppClock clock,
      StaffAudit audit) {
    this.sections = sections;
    this.categories = categories;
    this.images = images;
    this.clock = clock;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public SectionList published() {
    customer();
    return new SectionList(views(sections.findByPublishedTrueOrderByPositionAscTitleKeyAscIdAsc()));
  }

  @Transactional(readOnly = true)
  public SectionList list() {
    staff(StaffRight.CATALOG_READ);
    return new SectionList(views(sections.findAllByOrderByPositionAscTitleKeyAscIdAsc()));
  }

  @Transactional
  public SectionBody create(JsonNode body) {
    staff(StaffRight.CATALOG_ACT);
    Draft draft =
        CustomerBodies.check(
            () -> SectionRules.section(CustomerBodies.fields(body, SectionRules.DETAILS)));
    AppSection row = AppSection.create(draft, clock.instant());
    if (sections.existsByTitleKeyAndIdNot(draft.titleKey(), row.getId())) {
      throw ApiException.badRequest(SectionRules.NAME_TAKEN);
    }
    sections.save(row);
    replace(row.getId(), draft.categories());
    return saved(Map.of(), false, one(row.getId()));
  }

  @Transactional
  public SectionBody update(UUID id, JsonNode body) {
    staff(StaffRight.CATALOG_ACT);
    AppSection row =
        sections.lockById(id).orElseThrow(() -> ApiException.notFound(SectionRules.NOT_FOUND));
    Draft draft =
        CustomerBodies.check(
            () -> SectionRules.section(CustomerBodies.fields(body, SectionRules.DETAILS)));
    if (sections.existsByTitleKeyAndIdNot(draft.titleKey(), id)) {
      throw ApiException.badRequest(SectionRules.NAME_TAKEN);
    }
    SectionView before = one(id);
    row.apply(draft, clock.instant());
    sections.save(row);
    replace(id, draft.categories());
    return saved(fields(before), before.published(), one(id));
  }

  private SectionBody saved(Map<String, Object> before, boolean wasPublished, SectionView after) {
    audit.write(
        AuditEntry.of(
                wasPublished == after.published() ? "section.change" : "section.publish",
                "section",
                after.id())
            .change(before, fields(after)));
    return new SectionBody(after);
  }

  private static Map<String, Object> fields(SectionView section) {
    return Map.of(
        "title",
        section.title(),
        "position",
        section.position(),
        "published",
        section.published(),
        "categories",
        section.categories().stream()
            .map(
                category ->
                    Map.of(
                        "categoryName",
                        category.name(),
                        "images",
                        category.images().stream().map(ImageView::url).toList()))
            .toList());
  }

  public record ImageView(UUID id, String url) {}

  public record CategoryView(UUID id, String name, int position, List<ImageView> images) {}

  public record SectionView(
      UUID id, String title, int position, boolean published, List<CategoryView> categories) {}

  public record SectionList(List<SectionView> sections) {}

  public record SectionBody(SectionView section) {}

  private SectionView one(UUID id) {
    return views(List.of(sections.findById(id).orElseThrow())).get(0);
  }

  private List<SectionView> views(List<AppSection> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<UUID> sectionIds = new ArrayList<>();
    for (AppSection row : rows) {
      sectionIds.add(row.getId());
    }
    List<AppSectionCategory> stored = categories.findBySectionIdInOrderByPositionAsc(sectionIds);
    List<UUID> categoryIds = new ArrayList<>();
    for (AppSectionCategory category : stored) {
      categoryIds.add(category.getId());
    }
    List<AppSectionImage> storedImages =
        categoryIds.isEmpty()
            ? List.of()
            : images.findByCategoryIdInOrderByPositionAsc(categoryIds);
    Map<UUID, List<ImageView>> imagesByCategory = new LinkedHashMap<>();
    for (AppSectionImage image : storedImages) {
      imagesByCategory
          .computeIfAbsent(image.getCategoryId(), ignored -> new ArrayList<>())
          .add(new ImageView(image.getId(), image.getUrl()));
    }
    Map<UUID, List<CategoryView>> categoriesBySection = new LinkedHashMap<>();
    for (AppSectionCategory category : stored) {
      List<ImageView> pictures = imagesByCategory.get(category.getId());
      categoriesBySection
          .computeIfAbsent(category.getSectionId(), ignored -> new ArrayList<>())
          .add(
              new CategoryView(
                  category.getId(),
                  category.getName(),
                  category.getPosition(),
                  pictures == null ? List.of() : pictures));
    }
    List<SectionView> views = new ArrayList<>();
    for (AppSection row : rows) {
      List<CategoryView> group = categoriesBySection.get(row.getId());
      views.add(
          new SectionView(
              row.getId(),
              row.getTitle(),
              row.getPosition(),
              row.isPublished(),
              group == null ? List.of() : group));
    }
    return views;
  }

  private void replace(UUID sectionId, List<CategoryDraft> drafts) {
    List<AppSectionCategory> existing =
        categories.findBySectionIdInOrderByPositionAsc(List.of(sectionId));
    if (!existing.isEmpty()) {
      List<UUID> ids = new ArrayList<>();
      for (AppSectionCategory category : existing) {
        ids.add(category.getId());
      }
      images.deleteByCategoryIdIn(ids);
      categories.deleteBySectionId(sectionId);
      // Otherwise the new rows go in first, and a name that stays breaks the unique rule.
      categories.flush();
    }
    int position = 0;
    for (CategoryDraft draft : drafts) {
      AppSectionCategory category =
          categories.save(AppSectionCategory.create(sectionId, draft, position));
      position++;
      int imageAt = 0;
      for (ImageDraft image : draft.images()) {
        images.save(AppSectionImage.create(category.getId(), image, imageAt));
        imageAt++;
      }
    }
  }

  private static void staff(StaffRight right) {
    Principal actor = CurrentPrincipal.require();
    if (!right.allows(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
  }

  private void customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
  }
}
