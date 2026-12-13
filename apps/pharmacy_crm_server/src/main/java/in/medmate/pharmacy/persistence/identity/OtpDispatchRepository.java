package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.OtpDispatch;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OtpDispatchRepository extends JpaRepository<OtpDispatch, String> {}
