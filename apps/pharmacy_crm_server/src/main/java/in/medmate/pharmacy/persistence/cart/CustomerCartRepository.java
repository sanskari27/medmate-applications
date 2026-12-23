package in.medmate.pharmacy.persistence.cart;

import in.medmate.pharmacy.domain.cart.CustomerCart;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerCartRepository extends JpaRepository<CustomerCart, UUID> {

  // Lock the cart row before the line count so two adds cannot both pass the cap.
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select cart from CustomerCart cart where cart.accountId = :accountId")
  Optional<CustomerCart> lock(@Param("accountId") UUID accountId);

  /** A failed insert would end the transaction, so a row that is already there is no error. */
  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into customer_cart (account_id, created_at, updated_at)
          values (:accountId, :now, :now)
          on conflict do nothing
          """,
      nativeQuery = true)
  int openIfMissing(@Param("accountId") UUID accountId, @Param("now") Instant now);
}
