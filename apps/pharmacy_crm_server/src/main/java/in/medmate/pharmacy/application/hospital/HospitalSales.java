package in.medmate.pharmacy.application.hospital;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface HospitalSales {

  record Movement(String kind, String number, String billNumber, BigDecimal amount, Instant at) {}

  List<Movement> movements(UUID pharmacyId, UUID hospitalId);
}
