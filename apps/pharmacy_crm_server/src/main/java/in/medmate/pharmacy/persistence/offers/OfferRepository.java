package in.medmate.pharmacy.persistence.offers;

import in.medmate.pharmacy.domain.offers.Offer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfferRepository extends JpaRepository<Offer, UUID> {

  List<Offer> findByPharmacyIdOrderByCreatedAtDescCodeDesc(UUID pharmacyId);

  Optional<Offer> findByPharmacyIdAndCode(UUID pharmacyId, String code);
}
