package in.medmate.pharmacy.persistence.cart;

import in.medmate.pharmacy.domain.cart.CustomerCart;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerCartRepository extends JpaRepository<CustomerCart, UUID> {

  // Lock the cart row before the line count so two adds cannot both pass the cap.
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select cart from CustomerCart cart where cart.accountId = :accountId")
  Optional<CustomerCart> lock(@Param("accountId") UUID accountId);
}
