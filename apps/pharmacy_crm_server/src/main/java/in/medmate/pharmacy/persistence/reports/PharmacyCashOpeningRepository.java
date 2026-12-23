package in.medmate.pharmacy.persistence.reports;

import in.medmate.pharmacy.domain.reports.PharmacyCashOpening;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacyCashOpeningRepository
    extends JpaRepository<PharmacyCashOpening, PharmacyCashOpening.Key> {}
