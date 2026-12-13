package in.medmate.pharmacy.application.care;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import in.medmate.pharmacy.persistence.care.CareReminderRepository;
import in.medmate.pharmacy.persistence.care.CustomerDoseRepository;
import in.medmate.pharmacy.persistence.care.CustomerMedicineRepository;
import in.medmate.pharmacy.persistence.care.CustomerPrescriptionRepository;
import in.medmate.pharmacy.persistence.care.FamilyMemberRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CareErasureTest {

  @Test
  void eraseDeletesCabinetRowsBeforeTheFamily() {
    CareReminderRepository reminders = mock(CareReminderRepository.class);
    CustomerDoseRepository doses = mock(CustomerDoseRepository.class);
    CustomerMedicineRepository medicines = mock(CustomerMedicineRepository.class);
    CustomerPrescriptionRepository prescriptions = mock(CustomerPrescriptionRepository.class);
    FamilyMemberRepository members = mock(FamilyMemberRepository.class);
    CareErasure erasure = new CareErasure(reminders, doses, medicines, prescriptions, members);
    UUID accountId = UUID.randomUUID();
    erasure.erase(accountId);
    var order = inOrder(reminders, doses, medicines, prescriptions, members);
    order.verify(reminders).deleteByAccountId(accountId);
    order.verify(doses).deleteByAccountId(accountId);
    order.verify(medicines).deleteByAccountId(accountId);
    order.verify(prescriptions).deleteByAccountId(accountId);
    order.verify(members).deleteByAccountId(accountId);
  }
}
