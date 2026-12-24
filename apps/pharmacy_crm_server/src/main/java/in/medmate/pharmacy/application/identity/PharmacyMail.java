package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.messages.Outbox;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyMails.Text;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import org.springframework.stereotype.Component;

/** Sends an email to the owner of a pharmacy, in the transaction of the change that it is about. */
@Component
public class PharmacyMail {

  private final Outbox outbox;
  private final AccountRepository accounts;

  public PharmacyMail(Outbox outbox, AccountRepository accounts) {
    this.outbox = outbox;
    this.accounts = accounts;
  }

  public void send(Pharmacy pharmacy, Text text) {
    String phone =
        accounts.findById(pharmacy.getOwnerAccountId()).map(Account::getPhone).orElse(null);
    outbox.email(
        new Outbox.Email(
            text.type(),
            pharmacy.getEmail(),
            phone,
            text.subject(),
            text.body(),
            "pharmacy",
            pharmacy.getId()));
  }
}
