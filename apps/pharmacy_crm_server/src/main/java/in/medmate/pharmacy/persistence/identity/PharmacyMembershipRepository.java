package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacyMembership;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyMembershipRepository extends JpaRepository<PharmacyMembership, UUID> {

  List<PharmacyMembership> findByPharmacyId(UUID pharmacyId);
}
