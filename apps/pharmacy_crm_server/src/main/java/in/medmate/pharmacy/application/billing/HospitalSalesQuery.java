package in.medmate.pharmacy.application.billing;

import in.medmate.pharmacy.application.hospital.HospitalSales;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class HospitalSalesQuery implements HospitalSales {

  private final BillRepository bills;
  private final SaleReturnRepository returns;

  public HospitalSalesQuery(BillRepository bills, SaleReturnRepository returns) {
    this.bills = bills;
    this.returns = returns;
  }

  @Override
  public List<Movement> movements(UUID pharmacyId, UUID hospitalId) {
    List<Bill> sold =
        bills.findByPharmacyIdAndHospitalIdOrderBySoldAtDescNumberDesc(pharmacyId, hospitalId);
    Map<UUID, Bill> byId = new HashMap<>();
    List<UUID> ids = new ArrayList<>();
    List<Movement> rows = new ArrayList<>();
    for (Bill bill : sold) {
      byId.put(bill.getId(), bill);
      ids.add(bill.getId());
      rows.add(
          new Movement(
              "sale", bill.getNumber(), bill.getNumber(), bill.getPayable(), bill.getSoldAt()));
    }
    if (ids.isEmpty()) {
      return rows;
    }
    for (SaleReturn saleReturn : returns.findByPharmacyIdAndBillIdIn(pharmacyId, ids)) {
      Bill bill = byId.get(saleReturn.getBillId());
      if (bill == null) {
        continue;
      }
      rows.add(
          new Movement(
              "return",
              saleReturn.getCode(),
              bill.getNumber(),
              saleReturn.getAmount(),
              saleReturn.getRecordedAt()));
    }
    return rows;
  }
}
