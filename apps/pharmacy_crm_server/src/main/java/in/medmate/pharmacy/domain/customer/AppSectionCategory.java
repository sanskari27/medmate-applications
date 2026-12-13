package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.SectionRules.CategoryDraft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "app_section_category")
public class AppSectionCategory {

  @Id private UUID id;

  @Column(name = "section_id", nullable = false)
  private UUID sectionId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(name = "name_key", nullable = false, columnDefinition = "text")
  private String nameKey;

  @Column(nullable = false)
  private int position;

  protected AppSectionCategory() {}

  public static AppSectionCategory create(UUID sectionId, CategoryDraft draft, int position) {
    AppSectionCategory row = new AppSectionCategory();
    row.id = UUID.randomUUID();
    row.sectionId = sectionId;
    row.name = draft.name();
    row.nameKey = draft.nameKey();
    row.position = position;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getSectionId() {
    return sectionId;
  }

  public String getName() {
    return name;
  }

  public int getPosition() {
    return position;
  }
}
