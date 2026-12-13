package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.ProfileRules.Profile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "customer_profile")
public class CustomerProfile {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(columnDefinition = "text")
  private String email;

  private LocalDate birthday;

  @Column(columnDefinition = "text")
  private String gender;

  @Column(name = "blood_group", columnDefinition = "text")
  private String bloodGroup;

  @Column(nullable = false, columnDefinition = "text")
  private String allergies;

  @Column(name = "allergy_note", columnDefinition = "text")
  private String allergyNote;

  @Column(name = "emergency_name", columnDefinition = "text")
  private String emergencyName;

  @Column(name = "emergency_phone", columnDefinition = "text")
  private String emergencyPhone;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerProfile() {}

  public static CustomerProfile create(UUID accountId, Profile profile, Instant updatedAt) {
    CustomerProfile row = new CustomerProfile();
    row.accountId = accountId;
    row.apply(profile, updatedAt);
    return row;
  }

  public void apply(Profile profile, Instant updatedAt) {
    this.email = profile.email();
    this.birthday = profile.birthday();
    this.gender = profile.gender();
    this.bloodGroup = profile.bloodGroup();
    this.allergies = ProfileRules.join(profile.allergies());
    this.allergyNote = profile.allergyNote();
    this.emergencyName = profile.emergencyName();
    this.emergencyPhone = profile.emergencyPhone();
    this.updatedAt = updatedAt;
  }

  public String getEmail() {
    return email;
  }

  public LocalDate getBirthday() {
    return birthday;
  }

  public String getGender() {
    return gender;
  }

  public String getBloodGroup() {
    return bloodGroup;
  }

  public String getAllergies() {
    return allergies;
  }

  public String getAllergyNote() {
    return allergyNote;
  }

  public String getEmergencyName() {
    return emergencyName;
  }

  public String getEmergencyPhone() {
    return emergencyPhone;
  }
}
