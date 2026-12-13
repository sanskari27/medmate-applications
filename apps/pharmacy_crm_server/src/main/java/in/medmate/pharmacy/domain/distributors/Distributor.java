package in.medmate.pharmacy.domain.distributors;

import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "distributor")
public class Distributor {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(name = "code_number", nullable = false)
  private int codeNumber;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(name = "contact_person", columnDefinition = "text")
  private String contactPerson;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(columnDefinition = "text")
  private String email;

  @Column(columnDefinition = "text")
  private String gstin;

  @Column(name = "drug_licence_number", columnDefinition = "text")
  private String drugLicenceNumber;

  @Column(columnDefinition = "text")
  private String address;

  @Column(columnDefinition = "text")
  private String city;

  @Column(columnDefinition = "text")
  private String state;

  @Column(name = "payment_terms", nullable = false, columnDefinition = "text")
  private String paymentTerms;

  @Column(name = "opening_balance_rupees", nullable = false)
  private int openingBalanceRupees;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "show_in_purchases", nullable = false)
  private boolean showInPurchases;

  protected Distributor() {}

  public static Distributor create(UUID pharmacyId, int codeNumber, Draft draft) {
    Distributor row = new Distributor();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.codeNumber = codeNumber;
    row.code = DistributorRules.code("DST", codeNumber);
    row.apply(draft);
    return row;
  }

  public void apply(Draft draft) {
    this.name = draft.name();
    this.contactPerson = draft.contactPerson();
    this.phone = draft.phone();
    this.email = draft.email();
    this.gstin = draft.gstin();
    this.drugLicenceNumber = draft.drugLicenceNumber();
    this.address = draft.address();
    this.city = draft.city();
    this.state = draft.state();
    this.paymentTerms = draft.paymentTerms();
    this.openingBalanceRupees = draft.openingBalanceRupees();
    this.active = draft.active();
    this.showInPurchases = draft.showInPurchases();
  }

  public Draft draft() {
    return new Draft(
        name,
        contactPerson,
        phone,
        email,
        gstin,
        drugLicenceNumber,
        address,
        city,
        state,
        paymentTerms,
        openingBalanceRupees,
        active,
        showInPurchases);
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }
}
