package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.Account;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, UUID> {

  Optional<Account> findByPhoneAndAccountType(String phone, String accountType);

  List<Account> findByPhoneAndAccountTypeIn(String phone, Collection<String> accountTypes);

  List<Account> findByAccountTypeOrderByDisplayNameAscPhoneAsc(String accountType);

  boolean existsByPhoneAndAccountType(String phone, String accountType);
}
