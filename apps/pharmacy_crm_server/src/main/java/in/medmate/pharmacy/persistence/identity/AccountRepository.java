package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.Account;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {

  Optional<Account> findByPhoneAndAccountType(String phone, String accountType);

  List<Account> findByPhone(String phone);

  List<Account> findByPhoneAndAccountTypeIn(String phone, Collection<String> accountTypes);

  List<Account> findByAccountTypeOrderByDisplayNameAscPhoneAsc(String accountType);

  List<Account> findByAccountTypeAndDisabledFalseAndEmailIsNotNull(String accountType);

  boolean existsByAccountTypeAndDisabledFalseAndEmailIgnoreCase(String accountType, String email);

  boolean existsByPhoneAndAccountType(String phone, String accountType);

  boolean existsByIdAndAccountType(UUID id, String accountType);

  @Query("select account from Account account where account.accountType in ('admin', 'staff')")
  List<Account> platform();

  /**
   * Every admin, locked in the order of the id, so that two admins who act against each other take
   * turns and never wait for each other. Call it before anything else reads an account.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select account from Account account where account.accountType = 'admin' order by account.id")
  List<Account> lockAdmins();

  /**
   * The one place that says who counts as an admin for approvals. An admin who is only suspended
   * still counts, so suspending a colleague never starts "One admin only" (01). Somebody who never
   * signed in does not count, because the phone number can be wrong.
   */
  @Query(
      "select account.id from Account account"
          + " where account.accountType = 'admin' and account.disabled = false"
          + " and account.invited = false")
  List<UUID> activeAdmins();

  /** What a page says about an admin. */
  interface Named {
    UUID getId();

    String getName();

    Instant getSuspendedUntil();
  }

  /**
   * Reads no {@link Account}: one that is read before {@link #lockAdmins} keeps its old state, and
   * the rules behind the lock would then ask what was true a moment ago.
   */
  @Query(
      "select account.id as id, account.displayName as name, account.suspendedUntil as suspendedUntil"
          + " from Account account where account.id in :ids")
  List<Named> named(@Param("ids") Collection<UUID> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from Account account where account.id = :id")
  Optional<Account> lockById(@Param("id") UUID id);

  /**
   * Nobody can stop this person until the transaction ends. Rows that name the person can still be
   * written meanwhile, so a payment beside it never waits for this.
   */
  @Lock(LockModeType.PESSIMISTIC_READ)
  @Query("select account from Account account where account.id = :id")
  Optional<Account> shareById(@Param("id") UUID id);
}
