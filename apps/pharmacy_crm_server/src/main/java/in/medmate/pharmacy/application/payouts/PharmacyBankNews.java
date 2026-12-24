package in.medmate.pharmacy.application.payouts;

import in.medmate.pharmacy.application.identity.PharmacyMail;
import in.medmate.pharmacy.application.notifications.PharmacyNotice;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyMails;
import in.medmate.pharmacy.domain.identity.PharmacyMails.Text;
import in.medmate.pharmacy.domain.orders.PharmacyBankChange;
import org.springframework.stereotype.Component;

/**
 * Tells the owner about the bank details, in the console and by email. No number is in the text,
 * because the phone or the mailbox can be in wrong hands.
 */
@Component
class PharmacyBankNews {

  private final PharmacyMail mail;
  private final PharmacyNotice notice;

  PharmacyBankNews(PharmacyMail mail, PharmacyNotice notice) {
    this.mail = mail;
    this.notice = notice;
  }

  void tell(Pharmacy pharmacy, PharmacyBankChange change) {
    Text text = PharmacyMails.bank(change.getState(), change.old() != null);
    mail.send(pharmacy, text);
    notice.bank(
        pharmacy.getId(), change.getId() + ":" + change.getState(), text.subject(), text.body());
  }
}
