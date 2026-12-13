package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.SectionRules.ImageDraft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "app_section_category_image")
public class AppSectionImage {

  @Id private UUID id;

  @Column(name = "category_id", nullable = false)
  private UUID categoryId;

  @Column(nullable = false, columnDefinition = "text")
  private String url;

  @Column(nullable = false)
  private int position;

  protected AppSectionImage() {}

  public static AppSectionImage create(UUID categoryId, ImageDraft draft, int position) {
    AppSectionImage row = new AppSectionImage();
    row.id = UUID.randomUUID();
    row.categoryId = categoryId;
    row.url = draft.url();
    row.position = position;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCategoryId() {
    return categoryId;
  }

  public String getUrl() {
    return url;
  }
}
