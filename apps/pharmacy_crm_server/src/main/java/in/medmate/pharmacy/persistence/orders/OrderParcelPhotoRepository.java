package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.OrderParcelPhoto;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderParcelPhotoRepository extends JpaRepository<OrderParcelPhoto, UUID> {}
