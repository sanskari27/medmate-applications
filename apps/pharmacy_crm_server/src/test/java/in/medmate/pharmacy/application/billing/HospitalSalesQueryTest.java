package in.medmate.pharmacy.application.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.hospital.HospitalSales.Movement;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HospitalSalesQueryTest {

  private final BillRepository bills = mock(BillRepository.class);
  private final SaleReturnRepository returns = mock(SaleReturnRepository.class);
  private final HospitalSalesQuery query = new HospitalSalesQuery(bills, returns);

  @Test
  void salesAndReturnsBecomeMovements() {
    UUID pharmacyId = UUID.randomUUID();
    UUID hospitalId = UUID.randomUUID();
    when(bills.findByPharmacyIdAndHospitalIdOrderBySoldAtDescNumberDesc(pharmacyId, hospitalId))
        .thenReturn(List.of());
    assertThat(query.movements(pharmacyId, hospitalId)).isEmpty();

    UUID billId = UUID.randomUUID();
    Instant soldAt = Instant.parse("2026-12-13T04:30:00Z");
    Bill bill = mock(Bill.class);
    when(bill.getId()).thenReturn(billId);
    when(bill.getNumber()).thenReturn("INV-0001");
    when(bill.getPayable()).thenReturn(new BigDecimal("18.00"));
    when(bill.getSoldAt()).thenReturn(soldAt);
    SaleReturn matched = mock(SaleReturn.class);
    when(matched.getBillId()).thenReturn(billId);
    when(matched.getCode()).thenReturn("SRT-001");
    when(matched.getAmount()).thenReturn(new BigDecimal("9.00"));
    when(matched.getRecordedAt()).thenReturn(soldAt);
    SaleReturn orphan = mock(SaleReturn.class);
    when(orphan.getBillId()).thenReturn(UUID.randomUUID());
    when(bills.findByPharmacyIdAndHospitalIdOrderBySoldAtDescNumberDesc(pharmacyId, hospitalId))
        .thenReturn(List.of(bill));
    when(returns.findByPharmacyIdAndBillIdIn(pharmacyId, List.of(billId)))
        .thenReturn(List.of(orphan, matched));

    List<Movement> rows = query.movements(pharmacyId, hospitalId);
    assertThat(rows).hasSize(2);
    assertThat(rows.get(0).kind()).isEqualTo("sale");
    assertThat(rows.get(0).number()).isEqualTo("INV-0001");
    assertThat(rows.get(1).kind()).isEqualTo("return");
    assertThat(rows.get(1).billNumber()).isEqualTo("INV-0001");
    assertThat(rows.get(1).amount()).isEqualByComparingTo("9.00");
  }
}
