package in.medmate.pharmacy.domain.support;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "support_faq")
public class SupportFaq {

  @Id private UUID id;

  @Column(nullable = false, columnDefinition = "text")
  private String question;

  @Column(nullable = false, columnDefinition = "text")
  private String answer;

  @Column(nullable = false)
  private int position;

  @Column(nullable = false)
  private boolean published;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected SupportFaq() {}

  public static SupportFaq create(String question, String answer, int position, Instant createdAt) {
    SupportFaq faq = new SupportFaq();
    faq.id = UUID.randomUUID();
    faq.question = question;
    faq.answer = answer;
    faq.position = position;
    faq.published = true;
    faq.createdAt = createdAt;
    faq.updatedAt = createdAt;
    return faq;
  }

  public void revise(String question, String answer, boolean published, Instant updatedAt) {
    this.question = question;
    this.answer = answer;
    this.published = published;
    this.updatedAt = updatedAt;
  }

  public void place(int position) {
    this.position = position;
  }

  public UUID getId() {
    return id;
  }

  public String getQuestion() {
    return question;
  }

  public String getAnswer() {
    return answer;
  }

  public int getPosition() {
    return position;
  }

  public boolean isPublished() {
    return published;
  }
}
