package in.medmate.pharmacy.domain.employees;

import in.medmate.pharmacy.shared.security.SecretText;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "employee")
@IdClass(Employee.Key.class)
@DynamicUpdate
public class Employee {

  public static final class Key implements Serializable {

    public UUID pharmacyId;

    public String code;

    public Key() {}

    public Key(UUID pharmacyId, String code) {
      this.pharmacyId = pharmacyId;
      this.code = code;
    }

    @Override
    public boolean equals(Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof Key key)) {
        return false;
      }
      return Objects.equals(pharmacyId, key.pharmacyId) && Objects.equals(code, key.code);
    }

    @Override
    public int hashCode() {
      return Objects.hash(pharmacyId, code);
    }
  }

  @Id
  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Id
  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(nullable = false, columnDefinition = "text")
  private String position;

  @Column(columnDefinition = "text")
  private String department;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(columnDefinition = "text")
  private String email;

  @Column(columnDefinition = "text")
  private String address;

  private LocalDate dob;

  @Column(name = "joined_on")
  private LocalDate joinedOn;

  @Column(nullable = false, columnDefinition = "text")
  private String employment;

  @Column(nullable = false)
  private int salary;

  @Column(nullable = false, columnDefinition = "text")
  private String status;

  @Column(columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String pan;

  @Column(columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String aadhaar;

  @Column(name = "bank_name", columnDefinition = "text")
  private String bankName;

  @Column(name = "account_name", columnDefinition = "text")
  private String accountName;

  @Column(name = "account_number", columnDefinition = "text")
  @Convert(converter = SecretText.class)
  private String accountNumber;

  @Column(columnDefinition = "text")
  private String ifsc;

  @Column(columnDefinition = "text")
  private String upi;

  @Column(name = "emergency_name", columnDefinition = "text")
  private String emergencyName;

  @Column(name = "emergency_phone", columnDefinition = "text")
  private String emergencyPhone;

  @Column(columnDefinition = "text")
  private String note;

  @Column(name = "blood_group", columnDefinition = "text")
  private String bloodGroup;

  @Column(name = "photo_key", columnDefinition = "text")
  private String photoKey;

  @Column(name = "photo_content_type", columnDefinition = "text")
  private String photoContentType;

  @Column(name = "photo_file_name", columnDefinition = "text")
  private String photoFileName;

  protected Employee() {}

  public static Employee create(UUID pharmacyId, String code, EmployeeRules.Patch patch) {
    Employee row = new Employee();
    row.pharmacyId = pharmacyId;
    row.code = code;
    row.apply(patch);
    return row;
  }

  // @DynamicUpdate writes only the columns this patch sets.
  public void apply(EmployeeRules.Patch patch) {
    if (patch.has("name")) {
      name = patch.text("name");
    }
    if (patch.has("phone")) {
      phone = patch.text("phone");
    }
    if (patch.has("position")) {
      position = patch.text("position");
    }
    if (patch.has("department")) {
      department = patch.text("department");
    }
    if (patch.has("email")) {
      email = patch.text("email");
    }
    if (patch.has("address")) {
      address = patch.text("address");
    }
    if (patch.has("dob")) {
      dob = patch.date("dob");
    }
    if (patch.has("joinedOn")) {
      joinedOn = patch.date("joinedOn");
    }
    if (patch.has("employment")) {
      employment = patch.text("employment");
    }
    if (patch.has("salary")) {
      salary = patch.salary();
    }
    if (patch.has("status")) {
      status = patch.text("status");
    }
    if (patch.has("pan")) {
      pan = patch.text("pan");
    }
    if (patch.has("aadhaar")) {
      aadhaar = patch.text("aadhaar");
    }
    if (patch.has("bankName")) {
      bankName = patch.text("bankName");
    }
    if (patch.has("accountName")) {
      accountName = patch.text("accountName");
    }
    if (patch.has("accountNumber")) {
      accountNumber = patch.text("accountNumber");
    }
    if (patch.has("ifsc")) {
      ifsc = patch.text("ifsc");
    }
    if (patch.has("upi")) {
      upi = patch.text("upi");
    }
    if (patch.has("emergencyName")) {
      emergencyName = patch.text("emergencyName");
    }
    if (patch.has("emergencyPhone")) {
      emergencyPhone = patch.text("emergencyPhone");
    }
    if (patch.has("note")) {
      note = patch.text("note");
    }
    if (patch.has("bloodGroup")) {
      bloodGroup = patch.text("bloodGroup");
    }
  }

  public void usePhoto(String key, String contentType, String fileName) {
    this.photoKey = key;
    this.photoContentType = contentType;
    this.photoFileName = fileName;
  }

  public void clearPhoto() {
    this.photoKey = null;
    this.photoContentType = null;
    this.photoFileName = null;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getPosition() {
    return position;
  }

  public String getDepartment() {
    return department;
  }

  public String getPhone() {
    return phone;
  }

  public String getEmail() {
    return email;
  }

  public String getAddress() {
    return address;
  }

  public LocalDate getDob() {
    return dob;
  }

  public LocalDate getJoinedOn() {
    return joinedOn;
  }

  public String getEmployment() {
    return employment;
  }

  public int getSalary() {
    return salary;
  }

  public String getStatus() {
    return status;
  }

  public String getPan() {
    return pan;
  }

  public String getAadhaar() {
    return aadhaar;
  }

  public String getBankName() {
    return bankName;
  }

  public String getAccountName() {
    return accountName;
  }

  public String getAccountNumber() {
    return accountNumber;
  }

  public String getIfsc() {
    return ifsc;
  }

  public String getUpi() {
    return upi;
  }

  public String getEmergencyName() {
    return emergencyName;
  }

  public String getEmergencyPhone() {
    return emergencyPhone;
  }

  public String getNote() {
    return note;
  }

  public String getBloodGroup() {
    return bloodGroup;
  }

  public String getPhotoKey() {
    return photoKey;
  }

  public String getPhotoContentType() {
    return photoContentType;
  }

  public String getPhotoFileName() {
    return photoFileName;
  }
}
