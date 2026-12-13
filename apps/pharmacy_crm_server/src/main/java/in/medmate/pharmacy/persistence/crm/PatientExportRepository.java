package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.PatientExport;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientExportRepository extends JpaRepository<PatientExport, UUID> {}
