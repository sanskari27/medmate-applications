package in.medmate.pharmacy.domain.care;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "customer_family_member")
public class FamilyMember {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "display_name", nullable = false, columnDefinition = "text")
  private String displayName;

  @Column(nullable = false, columnDefinition = "text")
  private String relation;

  @Column(name = "age_years")
  private Integer ageYears;

  private LocalDate birthday;

  @Column(nullable = false, columnDefinition = "text")
  private String conditions;

  @Column(nullable = false, columnDefinition = "text")
  private String allergies;

  @Column(columnDefinition = "text")
  private String mobile;

  @Column(nullable = false)
  private boolean consent;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected FamilyMember() {}

  public static FamilyMember self(UUID accountId, String name, Instant now) {
    FamilyMember row = new FamilyMember();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.displayName = name;
    row.relation = "self";
    row.conditions = "";
    row.allergies = "";
    row.consent = true;
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  public static FamilyMember create(
      UUID accountId,
      String name,
      String relation,
      Integer ageYears,
      LocalDate birthday,
      String conditions,
      String allergies,
      String mobile,
      Instant now) {
    FamilyMember row = new FamilyMember();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.createdAt = now;
    row.apply(name, relation, ageYears, birthday, conditions, allergies, mobile, true, now);
    return row;
  }

  public void apply(
      String name,
      String relation,
      Integer ageYears,
      LocalDate birthday,
      String conditions,
      String allergies,
      String mobile,
      boolean consent,
      Instant now) {
    this.displayName = name;
    this.relation = relation;
    this.ageYears = ageYears;
    this.birthday = birthday;
    this.conditions = conditions;
    this.allergies = allergies;
    this.mobile = mobile;
    this.consent = consent;
    this.updatedAt = now;
  }

  public UUID getId() {
    return id;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getRelation() {
    return relation;
  }

  public Integer getAgeYears() {
    return ageYears;
  }

  public LocalDate getBirthday() {
    return birthday;
  }

  public String getConditions() {
    return conditions;
  }

  public String getAllergies() {
    return allergies;
  }

  public String getMobile() {
    return mobile;
  }

  public boolean isConsent() {
    return consent;
  }
}
