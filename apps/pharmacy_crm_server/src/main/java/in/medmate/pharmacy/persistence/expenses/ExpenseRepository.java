package in.medmate.pharmacy.persistence.expenses;

import in.medmate.pharmacy.domain.expenses.Expense;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

  List<Expense> findByPharmacyIdOrderBySpentOnDescSeqDesc(UUID pharmacyId);

  List<Expense> findByPharmacyIdAndVoidedAtIsNullOrderBySpentOnDescSeqDesc(UUID pharmacyId);

  Optional<Expense> findByPharmacyIdAndNumber(UUID pharmacyId, String number);

  List<Expense> findByPharmacyIdAndVoidedAtIsNullAndSpentOnGreaterThanEqualAndSpentOnLessThanEqual(
      UUID pharmacyId, java.time.LocalDate from, java.time.LocalDate to);

  Optional<Expense> findByPharmacyIdAndIdempotencyKey(UUID pharmacyId, String idempotencyKey);

  @Query(
      """
      select coalesce(max(expense.seq), 0) from Expense expense
      where expense.pharmacyId = :pharmacyId
      """)
  int maxSeq(@Param("pharmacyId") UUID pharmacyId);
}
