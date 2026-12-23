package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.Account;
import jakarta.persistence.LockModeType;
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

  List<Account> findByPhoneAndAccountTypeIn(String phone, Collection<String> accountTypes);

  List<Account> findByAccountTypeOrderByDisplayNameAscPhoneAsc(String accountType);

  boolean existsByPhoneAndAccountType(String phone, String accountType);

  boolean existsByIdAndAccountType(UUID id, String accountType);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from Account account where account.id = :id")
  Optional<Account> lockById(@Param("id") UUID id);
}
