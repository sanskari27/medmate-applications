package in.medmate.pharmacy.application.customer;

import in.medmate.pharmacy.application.care.CareErasure;
import in.medmate.pharmacy.application.cart.CartService;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.prescriptions.PrescriptionErasure;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.ProfileRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.persistence.customer.CustomerPrivacyRepository;
import in.medmate.pharmacy.persistence.customer.CustomerProfileRepository;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.customer.PartnerInterestRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.RefreshSessionRepository;
import in.medmate.pharmacy.persistence.messages.SentMessageRepository;
import in.medmate.pharmacy.persistence.notifications.DevicePushTokenRepository;
import in.medmate.pharmacy.persistence.orders.CustomerOrderRepository;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes a customer. Orders, bills and the wallet ledger stay, because tax and medicine law need
 * them, but the order no longer holds the address.
 */
@Service
public class AccountErasure {

  private static final Logger log = LoggerFactory.getLogger(AccountErasure.class);

  private final AccountRepository accounts;
  private final RefreshSessionRepository sessions;
  private final CustomerOrderRepository orders;
  private final CareErasure care;
  private final PrescriptionErasure prescriptions;
  private final CartService carts;
  private final DeliveryAddressRepository addresses;
  private final CustomerProfileRepository profiles;
  private final CustomerPrivacyRepository privacy;
  private final PartnerInterestRepository interests;
  private final DevicePushTokenRepository devices;
  private final SupportCaseRepository cases;
  private final PatientService patients;
  private final SentMessageRepository messages;
  private final AppClock clock;

  public AccountErasure(
      AccountRepository accounts,
      RefreshSessionRepository sessions,
      CustomerOrderRepository orders,
      CareErasure care,
      PrescriptionErasure prescriptions,
      CartService carts,
      DeliveryAddressRepository addresses,
      CustomerProfileRepository profiles,
      CustomerPrivacyRepository privacy,
      PartnerInterestRepository interests,
      DevicePushTokenRepository devices,
      SupportCaseRepository cases,
      PatientService patients,
      SentMessageRepository messages,
      AppClock clock) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.orders = orders;
    this.care = care;
    this.prescriptions = prescriptions;
    this.carts = carts;
    this.addresses = addresses;
    this.profiles = profiles;
    this.privacy = privacy;
    this.interests = interests;
    this.devices = devices;
    this.cases = cases;
    this.patients = patients;
    this.messages = messages;
    this.clock = clock;
  }

  @Transactional
  public void erase() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    UUID id = actor.accountId();
    // Checkout takes the same lock, so no order can start while the account goes away.
    Account account = accounts.lockById(id).orElseThrow();
    if (orders.existsByAccountIdAndStatusNotIn(id, OrderRules.finished())) {
      throw ApiException.conflict(ProfileRules.OPEN_ORDER);
    }
    messages.forgetCustomer(account.getPhone());
    account.erase();
    accounts.save(account);
    carts.clear(id);
    care.erase(id);
    prescriptions.erase(id);
    addresses.deleteByAccountId(id);
    interests.deleteByAccountId(id);
    devices.deleteByAccountId(id);
    cases.deleteByOpenedByAndPharmacyIdIsNull(id);
    patients.unlinkAccount(id);
    orders.forgetPlaces(id);
    profiles.deleteRow(id);
    privacy.deleteRow(id);
    sessions.revokeAll(id, clock.instant());
    log.info("customer account erased accountId={}", id);
  }
}
