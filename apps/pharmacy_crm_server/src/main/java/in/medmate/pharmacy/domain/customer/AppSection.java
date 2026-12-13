package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.SectionRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_section")
public class AppSection {

  @Id private UUID id;

  @Column(nullable = false, columnDefinition = "text")
  private String title;

  @Column(name = "title_key", nullable = false, columnDefinition = "text")
  private String titleKey;

  @Column(nullable = false)
  private int position;

  @Column(nullable = false)
  private boolean published;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected AppSection() {}

  public static AppSection create(Draft draft, Instant updatedAt) {
    AppSection row = new AppSection();
    row.id = UUID.randomUUID();
    row.apply(draft, updatedAt);
    return row;
  }

  public void apply(Draft draft, Instant updatedAt) {
    this.title = draft.title();
    this.titleKey = draft.titleKey();
    this.position = draft.position();
    this.published = draft.published();
    this.updatedAt = updatedAt;
  }

  public UUID getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }

  public int getPosition() {
    return position;
  }

  public boolean isPublished() {
    return published;
  }
}
