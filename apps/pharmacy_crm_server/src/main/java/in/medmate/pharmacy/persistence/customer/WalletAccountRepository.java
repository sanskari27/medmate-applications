package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.WalletAccount;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {

  boolean existsByReferralCode(String referralCode);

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
