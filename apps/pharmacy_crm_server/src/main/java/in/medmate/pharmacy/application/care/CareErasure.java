package in.medmate.pharmacy.application.care;

import in.medmate.pharmacy.persistence.care.CareReminderRepository;
import in.medmate.pharmacy.persistence.care.CustomerDoseRepository;
import in.medmate.pharmacy.persistence.care.CustomerMedicineRepository;
import in.medmate.pharmacy.persistence.care.CustomerPrescriptionRepository;
import in.medmate.pharmacy.persistence.care.FamilyMemberRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CareErasure {

  private final CareReminderRepository reminders;
  private final CustomerDoseRepository doses;
  private final CustomerMedicineRepository medicines;
  private final CustomerPrescriptionRepository prescriptions;
  private final FamilyMemberRepository members;

  public CareErasure(
      CareReminderRepository reminders,
      CustomerDoseRepository doses,
      CustomerMedicineRepository medicines,
      CustomerPrescriptionRepository prescriptions,
      FamilyMemberRepository members) {
    this.reminders = reminders;
    this.doses = doses;
    this.medicines = medicines;
    this.prescriptions = prescriptions;
    this.members = members;
  }

  @Transactional
  public void erase(UUID accountId) {
    reminders.deleteByAccountId(accountId);
    doses.deleteByAccountId(accountId);
    medicines.deleteByAccountId(accountId);
    prescriptions.deleteByAccountId(accountId);
    members.deleteByAccountId(accountId);
  }
}
