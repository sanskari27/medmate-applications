package in.medmate.pharmacy.persistence.employees;

import in.medmate.pharmacy.domain.employees.Employee;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Employee.Key> {

  Optional<Employee> findByPharmacyIdAndCode(UUID pharmacyId, String code);

  List<Employee> findByPharmacyId(UUID pharmacyId);

  @Query("select employee.code from Employee employee where employee.pharmacyId = :pharmacyId")
  List<String> findCodes(@Param("pharmacyId") UUID pharmacyId);
}
