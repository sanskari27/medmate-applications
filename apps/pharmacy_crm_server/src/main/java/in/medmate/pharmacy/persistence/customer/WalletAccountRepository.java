package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.WalletAccount;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select wallet from WalletAccount wallet where wallet.customerId = :id")
  Optional<WalletAccount> lock(@Param("id") UUID id);

  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into customer_wallet (customer_id, balance, referral_code, created_at)
          values (:id, 0, :code, :now)
          on conflict do nothing
          """,
      nativeQuery = true)
  int openIfMissing(@Param("id") UUID id, @Param("code") String code, @Param("now") Instant now);

  Optional<WalletAccount> findByReferralCode(String referralCode);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update WalletAccount wallet
      set wallet.referredBy = :referrerId
      where wallet.customerId = :id and wallet.referredBy is null
      """)
  int attach(@Param("id") UUID id, @Param("referrerId") UUID referrerId);
}
