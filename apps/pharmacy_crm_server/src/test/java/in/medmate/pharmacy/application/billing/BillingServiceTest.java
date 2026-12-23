package in.medmate.pharmacy.application.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.billing.BillingService.BillBody;
import in.medmate.pharmacy.application.billing.BillingService.OnlineSale;
import in.medmate.pharmacy.application.billing.BillingService.ReturnBody;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.crm.PatientService.CounterCustomer;
import in.medmate.pharmacy.application.hospital.HospitalService;
import in.medmate.pharmacy.application.hospital.HospitalService.Buyer;
import in.medmate.pharmacy.application.stock.ShelfBatch;
import in.medmate.pharmacy.application.stock.ShelfMoves;
import in.medmate.pharmacy.application.stock.ShelfMoves.Moved;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.BillCounter;
import in.medmate.pharmacy.domain.billing.BillLine;
import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.billing.BillRules.Priced;
import in.medmate.pharmacy.domain.billing.BillRules.PricedLine;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.offers.Offer;
import in.medmate.pharmacy.domain.offers.OfferRules.Draft;
import in.medmate.pharmacy.persistence.billing.BillCounterRepository;
import in.medmate.pharmacy.persistence.billing.BillLineRepository;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnLineRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.offers.OfferRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class BillingServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final BillRepository bills = mock(BillRepository.class);
  private final BillLineRepository billLines = mock(BillLineRepository.class);
  private final BillCounterRepository counters = mock(BillCounterRepository.class);
  private final SaleReturnRepository returns = mock(SaleReturnRepository.class);
  private final SaleReturnLineRepository returnLines = mock(SaleReturnLineRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final OfferRepository offers = mock(OfferRepository.class);
  private final ShelfMoves moves = mock(ShelfMoves.class);
  private final PatientService patients = mock(PatientService.class);
  private final HospitalService hospitals = mock(HospitalService.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final BillingService service =
      new BillingService(
          bills,
          billLines,
          counters,
          returns,
          returnLines,
          pharmacies,
          accounts,
          offers,
          moves,
          patients,
          hospitals,
          mock(in.medmate.pharmacy.application.orders.PayoutService.class),
          clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final List<BillLine> storedLines = new ArrayList<>();
  private BillCounter heldCounter;
  private Pharmacy pharmacy;

  @BeforeEach
  void setUp() {
    when(patients.recordReturn(any(), any(), any(), any(), any(), any()))
        .thenReturn(new BigDecimal("0.00"));
    heldCounter = null;
    storedLines.clear();
    pharmacy = pharmacy();
    when(counters.lock(any())).thenAnswer(invocation -> Optional.ofNullable(heldCounter));
    when(counters.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              heldCounter = invocation.getArgument(0);
              return heldCounter;
            });
    when(bills.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(bills.findByPharmacyIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
    when(bills.findByPharmacyIdAndOrderId(any(), any())).thenReturn(Optional.empty());
    when(bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(any())).thenReturn(List.of());
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(List.of());
    when(bills.countPapers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any()))
        .thenReturn(0L);
    when(billLines.save(any()))
        .thenAnswer(
            invocation -> {
              BillLine line = invocation.getArgument(0);
              storedLines.add(line);
              return line;
            });
    when(billLines.findByBillIdOrderByPositionAsc(any()))
        .thenAnswer(invocation -> List.copyOf(storedLines));
    when(returns.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(returns.codes(any())).thenReturn(List.of());
    when(returns.findByPharmacyId(any())).thenReturn(List.of());
    when(returnLines.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(returnLines.findByPharmacyId(any())).thenReturn(List.of());
    when(billLines.findByPharmacyId(any())).thenAnswer(invocation -> List.copyOf(storedLines));
    when(offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(any())).thenReturn(List.of());
    when(moves.list(eq(pharmacyId), any())).thenReturn(List.of(shelf("2027-06", "28.00")));
    when(moves.hsn(any(), any())).thenReturn("300490");
    when(moves.move(
            any(), any(), any(), anyInt(), anyBoolean(), anyInt(), anyInt(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              boolean restoring = invocation.getArgument(4);
              int units = invocation.getArgument(3);
              int paid = restoring ? invocation.getArgument(5) : units;
              int free = restoring ? invocation.getArgument(6) : 0;
              return new Moved(new BigDecimal("10.00"), paid, free);
            });
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800000001", "pharmacy", "Ada", NOW)));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void counterLookupReturnsTheKnownCustomerAndAZeroLimitWhenUnknown() {
    owner();
    when(patients.counterCustomer(pharmacyId, "9999999999"))
        .thenReturn(new CounterCustomer(true, "9999999999", "Ada", "500.00", "60.00"));
    when(patients.counterCustomer(pharmacyId, "9000000000"))
        .thenReturn(new CounterCustomer(false, "9000000000", null, "0.00", "0.00"));
    assertThat(service.customer("9999999999").customer().name()).isEqualTo("Ada");
    assertThat(service.customer("9999999999").customer().creditLimit()).isEqualTo("500.00");
    assertThat(service.customer("9000000000").customer().known()).isFalse();
    assertStatus(() -> service.customer("999"), HttpStatus.BAD_REQUEST, BillRules.PHONE);
  }

  @Test
  void ownerPostsACashBillAndARetryDoesNotMoveStockAgain() {
    owner();
    BillBody first = service.create(" bill-1 ", json(cash(2)));
    assertThat(first.bill().number()).isEqualTo("INV-0001");
    assertThat(first.bill().tender()).isEqualTo("cash");
    assertThat(first.bill().payable()).isEqualTo("60.00");
    assertThat(first.bill().subtotal()).isEqualTo("60.00");
    assertThat(first.bill().discount()).isEqualTo("0.00");
    assertThat(first.bill().fee()).isEqualTo("0.00");
    assertThat(first.bill().extraAmount()).isEqualTo("0.00");
    assertThat(first.bill().channel()).isEqualTo("counter");
    assertThat(first.bill().billedBy()).isEqualTo("Ada");
    assertThat(first.bill().lines().get(0).rate()).isEqualTo("10.00");
    assertThat(first.bill().lines().get(0).unitPrice()).isEqualTo("30.00");
    assertThat(first.bill().soldAt()).isEqualTo(NOW);
    ArgumentCaptor<Bill> saved = ArgumentCaptor.forClass(Bill.class);
    verify(bills).saveAndFlush(saved.capture());
    Bill bill = saved.getValue();
    assertThat(bill.getId()).isNotNull();
    assertThat(bill.getOrderId()).isNull();
    assertThat(bill.getIdempotencyKey()).isEqualTo("bill-1");
    assertThat(bill.getActorAccountId()).isEqualTo(accountId);
    assertThat(bill.getChannel()).isEqualTo("counter");
    BillLine line = storedLines.get(0);
    assertThat(line.getId()).isNotNull();
    assertThat(line.getBillId()).isEqualTo(bill.getId());
    assertThat(line.getRate()).isEqualByComparingTo("10.00");
    assertThat(line.getHsn()).isEqualTo("300490");
    assertThat(line.getPaidQty()).isEqualTo(2);
    assertThat(line.getFreeQty()).isZero();
    assertThat(first.bill().lines().get(0).hsn()).isEqualTo("300490");
    assertThat(first.bill().tenderReference()).isNull();
    assertThat(bill.getTenderReference()).isNull();
    verify(moves).move(pharmacyId, "med-a", "B1", 2, false, 0, 0, "INV-0001", accountId, NOW);

    when(bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, "bill-1"))
        .thenReturn(Optional.of(bill));
    BillBody retry = service.create("bill-1", null);
    assertThat(retry.bill().number()).isEqualTo("INV-0001");
    assertThat(retry.bill().payable()).isEqualTo("60.00");
    verify(moves, times(1))
        .move(any(), any(), any(), anyInt(), anyBoolean(), anyInt(), anyInt(), any(), any(), any());

    BillBody second = service.create("bill-2", json(cash(1)));
    assertThat(second.bill().number()).isEqualTo("INV-0002");
    assertThat(service.list(null, null, null, null, null, null, null, null).bills()).isEmpty();
    assertThat(service.list(null, null, null, null, null, null, null, null).salesThisMonth())
        .isEqualTo("0.00");
    assertThat(service.list(null, null, null, null, null, null, null, null).netThisMonth())
        .isEqualTo("0.00");
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(List.<Object[]>of(new Object[] {"sale", bill.getId()}));
    when(bills.countPapers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any()))
        .thenReturn(1L);
    when(bills.findByPharmacyIdAndIdIn(eq(pharmacyId), any())).thenReturn(List.of(bill));
    when(billLines.qtyByBill(eq(pharmacyId), any()))
        .thenReturn(List.<Object[]>of(new Object[] {bill.getId(), 2}));
    when(bills.monthSales(any(), any(), any())).thenReturn(new BigDecimal("60.00"));
    assertThat(service.list(null, null, null, null, null, null, null, null).bills().get(0).type())
        .isEqualTo("sale");
    assertThat(service.list(null, null, null, null, null, null, null, null).bills().get(0).number())
        .isEqualTo("INV-0001");
    assertThat(service.list(null, null, null, null, null, null, null, null).bills().get(0).items())
        .isEqualTo(2);
    assertThat(service.list(null, null, null, null, null, null, null, null).bills().get(0).tender())
        .isEqualTo("cash");
    assertThat(
            service.list(null, null, null, null, null, null, null, null).bills().get(0).payable())
        .isEqualTo("60.00");
    assertThat(service.list(null, null, null, null, null, null, null, null).salesThisMonth())
        .isEqualTo("60.00");
    assertThat(service.list(null, null, null, null, null, null, null, null).returnsThisMonth())
        .isEqualTo("0.00");
    when(bills.findByPharmacyIdAndNumber(pharmacyId, "INV-0001")).thenReturn(Optional.of(bill));
    assertThat(service.get("INV-0001").bill().lines().get(0).returnedQty()).isZero();
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800000001", "pharmacy", "  ", NOW)));
    assertThat(service.get("INV-0001").bill().billedBy()).isEmpty();
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919800000001", "pharmacy", null, NOW)));
    assertThat(service.get("INV-0001").bill().billedBy()).isEmpty();
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    assertThat(service.get("INV-0001").bill().billedBy()).isEmpty();
    assertThat(service.get("INV-0001").saleReturn()).isNull();
  }

  @Test
  void aReturnOpensByItsOwnNumber() {
    owner();
    PricedLine pricedLine =
        new PricedLine(
            0,
            "med-a",
            "Para",
            "Paracetamol",
            "B1",
            "2027-06",
            3,
            new BigDecimal("4.00"),
            new BigDecimal("4.00"),
            12,
            new BigDecimal("0.00"),
            null,
            null,
            new BigDecimal("10.00"));
    Priced priced =
        new Priced(
            "Ada",
            "9999999999",
            "cash",
            null,
            null,
            "none",
            new BigDecimal("0.00"),
            new BigDecimal("12.00"),
            new BigDecimal("2.00"),
            new BigDecimal("0.00"),
            new BigDecimal("10.00"),
            List.of(pricedLine));
    Bill bill =
        Bill.create(pharmacyId, "INV-0001", "counter", null, priced, "bill-1", accountId, NOW);
    BillLine line = BillLine.create(pharmacyId, bill.getId(), pricedLine, new BigDecimal("10.00"));
    SaleReturn saleReturn =
        SaleReturn.create(
            pharmacyId, bill.getId(), "RET-001", new BigDecimal("3.34"), accountId, NOW);
    SaleReturnLine returned =
        SaleReturnLine.create(
            pharmacyId,
            saleReturn.getId(),
            new BillRules.Take(0, 0, "med-a", "Para", "B1", 1, new BigDecimal("3.34")));
    when(returns.findByPharmacyIdAndCode(pharmacyId, "RET-001"))
        .thenReturn(Optional.of(saleReturn));
    when(bills.findByPharmacyIdAndId(pharmacyId, bill.getId())).thenReturn(Optional.of(bill));
    when(billLines.findByBillIdOrderByPositionAsc(bill.getId())).thenReturn(List.of(line));
    when(returnLines.findByPharmacyIdAndReturnIdOrderByPositionAsc(pharmacyId, saleReturn.getId()))
        .thenReturn(List.of(returned));
    BillBody body = service.get("RET-001");
    assertThat(body.bill()).isNull();
    assertThat(body.saleReturn().number()).isEqualTo("RET-001");
    assertThat(body.saleReturn().billNumber()).isEqualTo("INV-0001");
    assertThat(body.saleReturn().patientName()).isEqualTo("Ada");
    assertThat(body.saleReturn().amount()).isEqualTo("3.34");
    assertThat(body.saleReturn().lines().get(0).name()).isEqualTo("Para");
    assertThat(body.saleReturn().lines().get(0).qty()).isEqualTo(1);
    when(bills.findByPharmacyIdAndId(pharmacyId, bill.getId())).thenReturn(Optional.empty());
    assertStatus(() -> service.get("RET-001"), HttpStatus.NOT_FOUND, BillRules.BILL_MISSING);
    when(bills.findByPharmacyIdAndId(pharmacyId, bill.getId())).thenReturn(Optional.of(bill));
    when(billLines.findByBillIdOrderByPositionAsc(bill.getId())).thenReturn(List.of());
    assertStatus(() -> service.get("RET-001"), HttpStatus.NOT_FOUND, BillRules.BILL_MISSING);
  }

  @Test
  void hospitalBillSellsAtPurchaseRateAndSkipsThePatientFile() {
    owner();
    UUID hospitalId = UUID.randomUUID();
    when(hospitals.buyer(pharmacyId, hospitalId))
        .thenReturn(new Buyer(hospitalId, "City Hospital", "9999999999", null));
    BillBody posted =
        service.chargeHospital(
            hospitalId,
            "hosp-1",
            json("{\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":2}]}"));
    assertThat(posted.bill().channel()).isEqualTo("hospital");
    assertThat(posted.bill().tender()).isEqualTo("udhaar");
    assertThat(posted.bill().patientName()).isEqualTo("City Hospital");
    assertThat(posted.bill().payable()).isEqualTo("22.40");
    ArgumentCaptor<Bill> saved = ArgumentCaptor.forClass(Bill.class);
    verify(bills).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getHospitalId()).isEqualTo(hospitalId);
    verify(hospitals).recordSale(eq(pharmacyId), eq(hospitalId), eq(new BigDecimal("22.40")));
    verify(patients, never())
        .recordSale(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), any());

    when(bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, "hosp-1"))
        .thenReturn(Optional.of(saved.getValue()));
    assertThat(service.chargeHospital(hospitalId, "hosp-1", null).bill().number())
        .isEqualTo(posted.bill().number());
    verify(hospitals, times(1))
        .recordSale(eq(pharmacyId), eq(hospitalId), eq(new BigDecimal("22.40")));

    when(bills.findByPharmacyIdAndNumber(pharmacyId, saved.getValue().getNumber()))
        .thenReturn(Optional.of(saved.getValue()));
    service.refund(
        saved.getValue().getNumber(), null, json("{\"lines\":[{\"position\":0,\"qty\":1}]}"));
    verify(hospitals).recordReturn(eq(pharmacyId), eq(hospitalId), any());
    verify(patients, never()).recordReturn(any(), any(), any(), any(), any(), any());

    assertStatus(
        () -> service.chargeHospital(hospitalId, "hosp-2", null),
        HttpStatus.BAD_REQUEST,
        BillRules.NOT_OBJECT);
    assertStatus(
        () -> service.chargeHospital(hospitalId, "hosp-array", json("[]")),
        HttpStatus.BAD_REQUEST,
        BillRules.NOT_OBJECT);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(BillRules.CREATE));
    assertThat(
            service
                .chargeHospital(
                    hospitalId,
                    "hosp-3",
                    json("{\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1}]}"))
                .bill()
                .channel())
        .isEqualTo("hospital");

    when(bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, "hosp-race"))
        .thenReturn(Optional.empty(), Optional.of(saved.getValue()));
    when(bills.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
    assertThat(
            service
                .chargeHospital(
                    hospitalId,
                    "hosp-race",
                    json("{\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1}]}"))
                .bill()
                .number())
        .isEqualTo(saved.getValue().getNumber());
  }

  @Test
  void staffCapAndPermissionsAreCheckedBeforeStockMoves() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(BillRules.CREATE));
    BillBody created = service.create("staff-1", json(cash(1)));
    assertThat(created.bill().payable()).isEqualTo("30.00");
    assertStatus(
        () -> service.create("staff-2", json(percent())), HttpStatus.BAD_REQUEST, BillRules.CAP);
    verify(moves, times(1))
        .move(any(), any(), any(), anyInt(), anyBoolean(), anyInt(), anyInt(), any(), any(), any());

    CurrentPrincipal.clear();
    assertStatus(
        () -> service.create("bill-1", json(cash(1))),
        HttpStatus.UNAUTHORIZED,
        "Sign in to continue.");
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of());
    assertStatus(
        () -> service.create("bill-1", json(cash(1))),
        HttpStatus.FORBIDDEN,
        BillRules.CANNOT_CREATE);
    assertStatus(
        () -> service.list(null, null, null, null, null, null, null, null),
        HttpStatus.FORBIDDEN,
        BillRules.CANNOT_READ);
    assertStatus(() -> service.get("INV-0001"), HttpStatus.FORBIDDEN, BillRules.CANNOT_READ);
    assertStatus(() -> service.customer("9999999999"), HttpStatus.FORBIDDEN, BillRules.CANNOT_READ);
    assertStatus(
        () -> service.refund("INV-0001", null, json("{}")),
        HttpStatus.FORBIDDEN,
        BillRules.CANNOT_RETURN);
    verify(pharmacies, never()).findById(any());

    owner();
    assertStatus(
        () -> service.create(null, json(cash(1))), HttpStatus.BAD_REQUEST, BillRules.KEY_REQUIRED);
    assertStatus(
        () -> service.create("missing-body", null), HttpStatus.BAD_REQUEST, BillRules.NOT_OBJECT);
    assertStatus(
        () -> service.create("array-body", json("[]")),
        HttpStatus.BAD_REQUEST,
        BillRules.NOT_OBJECT);
    assertStatus(
        () -> service.refund("INV-0001", null, json("[]")),
        HttpStatus.BAD_REQUEST,
        BillRules.NOT_OBJECT);
    assertStatus(
        () ->
            service.create(
                "bad-phone",
                json(
                    "{\"patientName\":\"Ada\",\"patientPhone\":\"12\",\"tender\":\"cash\",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1}]}")),
        HttpStatus.BAD_REQUEST,
        BillRules.PHONE);
    assertStatus(
        () ->
            service.create(
                "walk-in",
                json(
                    "{\"patientName\":\"Walk-in\",\"patientPhone\":\"9999999999\",\"tender\":\"udhaar\",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1}]}")),
        HttpStatus.BAD_REQUEST,
        BillRules.UDHAAR);
    assertStatus(
        () -> service.create("short", json(cash(9))), HttpStatus.CONFLICT, BillRules.SHORT);
    assertStatus(
        () ->
            service.create(
                "missing",
                json(
                    "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\"nope\",\"batchNo\":\"B1\",\"qty\":1}]}")),
        HttpStatus.NOT_FOUND,
        BillRules.BATCH_MISSING);
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.create("locked", json(cash(1))),
        HttpStatus.NOT_FOUND,
        BillRules.PHARMACY_MISSING);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.list(null, null, null, null, null, null, null, null),
        HttpStatus.NOT_FOUND,
        BillRules.PHARMACY_MISSING);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    assertStatus(() -> service.get("INV-404"), HttpStatus.NOT_FOUND, BillRules.BILL_MISSING);
  }

  @Test
  void activeOfferBeatsAnInactiveOne() {
    owner();
    Offer active =
        Offer.create(
            pharmacyId,
            "OFR-002",
            new Draft("Six off", "SIX", "flat", new BigDecimal("6.00"), "product", "med-a", true),
            NOW);
    Offer inactive =
        Offer.create(
            pharmacyId,
            "OFR-001",
            new Draft("Old", "OLD", "pct", new BigDecimal("10.00"), "all", null, false),
            NOW);
    when(offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId))
        .thenReturn(List.of(inactive, active));
    BillBody body = service.create("offer-1", json(cash(2)));
    assertThat(body.bill().payable()).isEqualTo("48.00");
    assertThat(body.bill().lines().get(0).unitPrice()).isEqualTo("24.00");
    assertThat(body.bill().lines().get(0).offerId()).isEqualTo("OFR-002");
    assertThat(body.bill().lines().get(0).offerTitle()).isEqualTo("Six off");
    verify(moves)
        .move(
            eq(pharmacyId),
            eq("med-a"),
            eq("B1"),
            eq(2),
            eq(false),
            eq(0),
            eq(0),
            eq("INV-0001"),
            eq(accountId),
            eq(NOW));
  }

  @Test
  void duplicateInsertReturnsTheExistingBill() {
    owner();
    Bill existing = savedBill();
    when(billLines.findByBillIdOrderByPositionAsc(existing.getId())).thenReturn(storedLines);
    when(bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, "race"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(existing));
    when(bills.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
    BillBody raced = service.create("race", json(cash(1)));
    assertThat(raced.bill().number()).isEqualTo(existing.getNumber());
    verify(moves, never())
        .move(any(), any(), any(), anyInt(), anyBoolean(), anyInt(), anyInt(), any(), any(), any());

    when(bills.findByPharmacyIdAndIdempotencyKey(pharmacyId, "race-miss"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.create("race-miss", json(cash(1))))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID orderId = UUID.randomUUID();
    when(bills.findByPharmacyIdAndOrderId(pharmacyId, orderId))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(existing));
    BillBody online =
        service.sellOnline(
            new OnlineSale(
                pharmacyId,
                accountId,
                orderId,
                "Ada",
                "9999999999",
                "card",
                null,
                null,
                "Dr Rao",
                "RX-1",
                List.of(new BillingService.OnlineLine("med-a", "B1", 1, new BigDecimal("28.00")))));
    assertThat(online.bill().number()).isEqualTo(existing.getNumber());
  }

  @Test
  void onlineCardSaleIsCardAndASecondOrderCallDoesNotSellAgain() {
    CurrentPrincipal.clear();
    UUID orderId = UUID.randomUUID();
    AtomicReference<Bill> held = new AtomicReference<>();
    when(bills.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              held.set(invocation.getArgument(0));
              return held.get();
            });
    when(bills.findByPharmacyIdAndOrderId(eq(pharmacyId), eq(orderId)))
        .thenAnswer(invocation -> Optional.ofNullable(held.get()));
    OnlineSale sale =
        new OnlineSale(
            pharmacyId,
            accountId,
            orderId,
            "Ada",
            "9999999999",
            "card",
            new BigDecimal("2.00"),
            new BigDecimal("1.50"),
            "Dr Rao",
            "RX-1",
            List.of(new BillingService.OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))));
    BillBody first = service.sellOnline(sale);
    assertThat(first.bill().tender()).isEqualTo("card");
    assertThat(first.bill().tenderReference()).isNull();
    assertThat(first.bill().lines().get(0).hsn()).isEqualTo("300490");
    assertThat(first.bill().channel()).isEqualTo("online");
    assertThat(first.bill().payable()).isEqualTo("27.50");
    assertThat(first.bill().subtotal()).isEqualTo("28.00");
    assertThat(first.bill().discount()).isEqualTo("2.00");
    assertThat(first.bill().fee()).isEqualTo("1.50");
    assertThat(first.bill().lines().get(0).amount()).isEqualTo("27.50");
    assertThat(held.get().getTender()).isEqualTo("card");
    assertThat(held.get().getOrderId()).isEqualTo(orderId);
    assertThat(held.get().getIdempotencyKey()).isNull();
    assertThat(held.get().getActorAccountId()).isEqualTo(accountId);
    verify(offers, never()).findByPharmacyIdOrderByCreatedAtDescCodeDesc(any());
    verify(moves).move(pharmacyId, "med-a", "B1", 1, false, 0, 0, "INV-0001", accountId, NOW);

    OnlineSale retry =
        new OnlineSale(
            pharmacyId,
            accountId,
            orderId,
            "Ada",
            "9999999999",
            "udhaar",
            null,
            null,
            "Dr Rao",
            "RX-1",
            List.of());
    BillBody second = service.sellOnline(retry);
    assertThat(second.bill().tender()).isEqualTo("card");
    assertThat(second.bill().number()).isEqualTo("INV-0001");
    verify(moves, times(1))
        .move(any(), any(), any(), anyInt(), anyBoolean(), anyInt(), anyInt(), any(), any(), any());
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    null)),
        HttpStatus.BAD_REQUEST,
        BillRules.LINES);
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of())),
        HttpStatus.BAD_REQUEST,
        BillRules.LINES);

    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "udhaar",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of(
                        new BillingService.OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))))),
        HttpStatus.BAD_REQUEST,
        BillRules.TENDER);
    when(moves.list(eq(pharmacyId), any())).thenReturn(List.of(shelf("2020-01", "28.00")));
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of(
                        new BillingService.OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))))),
        HttpStatus.BAD_REQUEST,
        BillRules.EXPIRED);
    assertStatus(() -> service.sellOnline(null), HttpStatus.BAD_REQUEST, BillRules.ORDER);
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    accountId,
                    null,
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of())),
        HttpStatus.BAD_REQUEST,
        BillRules.ORDER);
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    pharmacyId,
                    null,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of())),
        HttpStatus.BAD_REQUEST,
        BillRules.ACTOR);
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    null,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of())),
        HttpStatus.NOT_FOUND,
        BillRules.PHARMACY_MISSING);
    UUID missing = UUID.randomUUID();
    when(pharmacies.lockById(missing)).thenReturn(Optional.empty());
    assertStatus(
        () ->
            service.sellOnline(
                new OnlineSale(
                    missing,
                    accountId,
                    UUID.randomUUID(),
                    "Ada",
                    "9999999999",
                    "card",
                    null,
                    null,
                    "Dr Rao",
                    "RX-1",
                    List.of())),
        HttpStatus.NOT_FOUND,
        BillRules.PHARMACY_MISSING);
  }

  @Test
  void partialReturnRestoresStockAndKeepsTheBillPosition() throws Exception {
    owner();
    PricedLine pricedLine =
        new PricedLine(
            0,
            "med-a",
            "Para",
            "Paracetamol",
            "B1",
            "2027-06",
            3,
            new BigDecimal("4.00"),
            new BigDecimal("4.00"),
            12,
            new BigDecimal("0.00"),
            null,
            null,
            new BigDecimal("10.00"));
    Priced priced =
        new Priced(
            "Ada",
            "9999999999",
            "cash",
            null,
            null,
            "none",
            new BigDecimal("0.00"),
            new BigDecimal("12.00"),
            new BigDecimal("2.00"),
            new BigDecimal("0.00"),
            new BigDecimal("10.00"),
            List.of(pricedLine));
    Bill bill =
        Bill.create(pharmacyId, "INV-0001", "counter", null, priced, "bill-1", accountId, NOW);
    BillLine line = BillLine.create(pharmacyId, bill.getId(), pricedLine, new BigDecimal("10.00"));
    when(bills.findByPharmacyIdAndNumber(pharmacyId, "INV-0001")).thenReturn(Optional.of(bill));
    when(billLines.findByBillIdOrderByPositionAsc(bill.getId())).thenReturn(List.of(line));
    ReturnBody body =
        service.refund("INV-0001", null, json("{\"lines\":[{\"position\":0,\"qty\":1}]}"));
    assertThat(body.saleReturn().number()).isEqualTo("RET-001");
    assertThat(body.saleReturn().billNumber()).isEqualTo("INV-0001");
    assertThat(body.saleReturn().amount()).isEqualTo("3.34");
    assertThat(body.saleReturn().patientName()).isEqualTo("Ada");
    assertThat(body.saleReturn().lines().get(0).billPosition()).isZero();
    assertThat(body.saleReturn().lines().get(0).position()).isZero();
    assertThat(body.saleReturn().lines().get(0).qty()).isEqualTo(1);
    assertThat(line.getReturnedQty()).isEqualTo(1);
    verify(moves).move(pharmacyId, "med-a", "B1", 1, true, 1, 0, "RET-001", accountId, NOW);
    ArgumentCaptor<SaleReturn> saleReturn = ArgumentCaptor.forClass(SaleReturn.class);
    verify(returns).saveAndFlush(saleReturn.capture());
    assertThat(saleReturn.getValue().getBillId()).isEqualTo(bill.getId());
    assertThat(saleReturn.getValue().getActorAccountId()).isEqualTo(accountId);
    assertThat(saleReturn.getValue().getCode()).isEqualTo("RET-001");
    assertThat(saleReturn.getValue().getAmount()).isEqualByComparingTo("3.34");
    assertThat(saleReturn.getValue().getRecordedAt()).isEqualTo(NOW);
    assertThat(saleReturn.getValue().getId()).isNotNull();
    ArgumentCaptor<SaleReturnLine> returnLine = ArgumentCaptor.forClass(SaleReturnLine.class);
    verify(returnLines).save(returnLine.capture());
    assertThat(returnLine.getValue().getPosition()).isZero();
    assertThat(returnLine.getValue().getBillPosition()).isZero();
    assertThat(returnLine.getValue().getQty()).isEqualTo(1);
    assertThat(returnLine.getValue().getAmount()).isEqualByComparingTo("3.34");
    assertStatus(
        () -> service.refund("INV-0001", null, null), HttpStatus.BAD_REQUEST, BillRules.NOT_OBJECT);
    assertStatus(
        () -> service.refund("INV-404", null, json("{\"lines\":[{\"position\":0,\"qty\":1}]}")),
        HttpStatus.NOT_FOUND,
        BillRules.BILL_MISSING);

    for (Class<?> type :
        List.of(
            Bill.class,
            BillLine.class,
            BillCounter.class,
            SaleReturn.class,
            SaleReturnLine.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
  }

  @Test
  void aLooseLineSellsAndReturnsTabletsOnTheSameBillLine() {
    owner();
    when(moves.list(eq(pharmacyId), any()))
        .thenReturn(
            List.of(
                new ShelfBatch(
                    "med-a",
                    "Para",
                    "Paracetamol",
                    false,
                    "B1",
                    "2027-06",
                    5,
                    new BigDecimal("10.00"),
                    new BigDecimal("30.00"),
                    12,
                    new BigDecimal("28.00"),
                    true,
                    4,
                    10)));
    when(moves.move(
            any(),
            any(),
            any(),
            anyInt(),
            anyInt(),
            anyBoolean(),
            anyInt(),
            anyInt(),
            anyInt(),
            anyInt(),
            any(),
            any(),
            any()))
        .thenReturn(new Moved(new BigDecimal("10.00"), 1, 0, 2, 0));
    BillBody posted =
        service.create(
            "loose-1",
            json(
                "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1,\"looseQty\":2}]}"));
    assertThat(posted.bill().payable()).isEqualTo("36.00");
    assertThat(storedLines.get(0).getLooseQty()).isEqualTo(2);
    ArgumentCaptor<Bill> saved = ArgumentCaptor.forClass(Bill.class);
    verify(bills).saveAndFlush(saved.capture());
    when(bills.findByPharmacyIdAndNumber(pharmacyId, "INV-0001"))
        .thenReturn(Optional.of(saved.getValue()));
    ReturnBody returned =
        service.refund(
            "INV-0001", null, json("{\"lines\":[{\"position\":0,\"qty\":0,\"looseQty\":1}]}"));
    assertThat(returned.saleReturn().lines().get(0).looseQty()).isEqualTo(1);
    ArgumentCaptor<SaleReturnLine> returnLine = ArgumentCaptor.forClass(SaleReturnLine.class);
    verify(returnLines).save(returnLine.capture());
    assertThat(returnLine.getValue().getLooseQty()).isEqualTo(1);
    verify(moves)
        .move(pharmacyId, "med-a", "B1", 1, 2, false, 0, 0, 0, 0, "INV-0001", accountId, NOW);
    verify(moves)
        .move(pharmacyId, "med-a", "B1", 0, 1, true, 0, 0, 1, 0, "RET-001", accountId, NOW);
  }

  @Test
  void cardUpiAndCashDoNotStoreAReference() {
    owner();
    BillBody posted = service.create("card-missing", json(tender("card", false, null)));
    assertThat(posted.bill().tender()).isEqualTo("card");
    assertThat(posted.bill().tenderReference()).isNull();
    BillBody cardKept = service.create("card-ref", json(tender("card", true, "KEEP")));
    assertThat(cardKept.bill().tenderReference()).isNull();
    BillBody upi = service.create("upi-missing", json(tender("upi", false, null)));
    assertThat(upi.bill().tender()).isEqualTo("upi");
    assertThat(upi.bill().tenderReference()).isNull();
    BillBody upiKept = service.create("upi-ref", json(tender("upi", true, "KEEP")));
    assertThat(upiKept.bill().tenderReference()).isNull();
    BillBody cash = service.create("cash-ref", json(tender("cash", true, "KEEP")));
    assertThat(cash.bill().tenderReference()).isNull();
    BillBody cod = service.create("cod-ref", json(tender("cod", true, "KEEP")));
    assertThat(cod.bill().tenderReference()).isNull();
  }

  @Test
  void theRegisterIncludesReturnsAndMonthTotalsIgnoreOtherMonths() {
    owner();
    PricedLine pricedLine =
        new PricedLine(
            0,
            "med-a",
            "Para",
            null,
            "B1",
            "2027-06",
            2,
            new BigDecimal("30.00"),
            new BigDecimal("30.00"),
            12,
            BigDecimal.ZERO,
            null,
            null,
            new BigDecimal("60.00"));
    Priced priced =
        new Priced(
            "Ada",
            "9999999999",
            "cash",
            null,
            null,
            "none",
            BigDecimal.ZERO,
            new BigDecimal("60.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("60.00"),
            List.of(pricedLine));
    Bill current =
        Bill.create(pharmacyId, "INV-0001", "counter", null, priced, "a", accountId, NOW, "REF-1");
    Instant november = Instant.parse("2026-11-15T00:00:00Z");
    Bill older =
        Bill.create(pharmacyId, "INV-0002", "online", null, priced, "b", accountId, november, null);
    SaleReturn inMonth =
        SaleReturn.create(
            pharmacyId, current.getId(), "RET-001", new BigDecimal("70.00"), accountId, NOW);
    SaleReturn oldReturn =
        SaleReturn.create(
            pharmacyId, older.getId(), "RET-002", new BigDecimal("5.00"), accountId, november);
    Instant nextYear = Instant.parse("2027-01-01T00:00:00Z");
    Bill future =
        Bill.create(
            pharmacyId, "INV-0003", "counter", null, priced, "c", accountId, nextYear, null);
    SaleReturn later =
        SaleReturn.create(
            pharmacyId, current.getId(), "RET-010", new BigDecimal("1.00"), accountId, nextYear);
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(
            List.of(
                new Object[] {"return", later.getId()},
                new Object[] {"sale", future.getId()},
                new Object[] {"return", inMonth.getId()},
                new Object[] {"sale", current.getId()},
                new Object[] {"return", oldReturn.getId()},
                new Object[] {"sale", older.getId()}));
    when(bills.countPapers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any()))
        .thenReturn(6L);
    when(bills.findByPharmacyIdAndIdIn(eq(pharmacyId), any()))
        .thenReturn(List.of(older, current, future));
    when(returns.findByPharmacyIdAndIdIn(eq(pharmacyId), any()))
        .thenReturn(List.of(oldReturn, inMonth, later));
    when(billLines.qtyByBill(eq(pharmacyId), any()))
        .thenReturn(List.<Object[]>of(new Object[] {current.getId(), 2}));
    when(bills.monthSales(eq(pharmacyId), any(), any())).thenReturn(new BigDecimal("60.00"));
    when(returns.monthAmount(eq(pharmacyId), any(), any())).thenReturn(new BigDecimal("71.00"));
    BillingService.BillList list = service.list(null, null, null, null, null, null, null, null);
    assertThat(list.bills()).hasSize(6);
    assertThat(list.bills().get(0).number()).isEqualTo("RET-010");
    assertThat(list.bills().get(0).type()).isEqualTo("return");
    assertThat(list.bills().get(0).tender()).isEqualTo("return");
    assertThat(list.bills().get(0).items()).isZero();
    assertThat(list.bills().get(0).payable()).isEqualTo("1.00");
    assertThat(list.bills().get(0).channel()).isEqualTo("counter");
    assertThat(list.bills())
        .anyMatch(
            row ->
                row.number().equals("INV-0001")
                    && row.type().equals("sale")
                    && "cash".equals(row.tender())
                    && "REF-1".equals(row.tenderReference())
                    && row.items() == 2);
    assertThat(list.bills()).anyMatch(row -> row.number().equals("INV-0002"));
    assertThat(list.salesThisMonth()).isEqualTo("60.00");
    assertThat(list.returnsThisMonth()).isEqualTo("71.00");
    assertThat(list.netThisMonth()).isEqualTo("-11.00");
    assertThat(list.page()).isEqualTo(1);
    assertThat(list.size()).isEqualTo(25);
    assertThat(list.total()).isEqualTo(6);
  }

  @Test
  void listAsksForOnePageAndIncludesEveryChannel() {
    owner();
    service.list("2", "1000", "Udhaar", "2026-12-18", "2026-12-18", null, null, null);
    verify(bills)
        .papers(
            eq(pharmacyId),
            eq(List.of("counter", "online", "hospital")),
            eq(0),
            eq(Instant.parse("2026-12-17T18:30:00Z")),
            eq(0),
            eq(Instant.parse("2026-12-18T18:30:00Z")),
            eq(0),
            eq("%udhaar%"),
            eq(1),
            eq(List.of("udhaar")),
            eq(1),
            eq(""),
            eq(1),
            eq(""),
            eq(1),
            eq(Instant.EPOCH),
            eq(""),
            eq(50),
            eq(50L));
    service.list(null, null, null, null, null, "hospital", "cash", "unpaid");
    verify(bills)
        .papers(
            eq(pharmacyId),
            eq(List.of("hospital")),
            eq(1),
            eq(Instant.EPOCH),
            eq(1),
            eq(Instant.EPOCH),
            eq(1),
            eq("%"),
            eq(0),
            eq(List.of("")),
            eq(0),
            eq("cash"),
            eq(0),
            eq("unpaid"),
            eq(1),
            eq(Instant.EPOCH),
            eq(""),
            eq(25),
            eq(0L));
    ArgumentCaptor<Instant> monthFrom = ArgumentCaptor.forClass(Instant.class);
    ArgumentCaptor<Instant> monthTo = ArgumentCaptor.forClass(Instant.class);
    verify(bills, times(2)).monthSales(eq(pharmacyId), monthFrom.capture(), monthTo.capture());
    assertThat(monthFrom.getAllValues()).containsOnly(Instant.parse("2026-11-30T18:30:00Z"));
    assertThat(monthTo.getAllValues()).containsOnly(Instant.parse("2026-12-31T18:30:00Z"));
    assertStatus(
        () -> service.list("0", "25", null, null, null, null, null, null),
        HttpStatus.BAD_REQUEST,
        BillRules.PAGE);
    assertStatus(
        () -> service.list("1", "25", null, "2026-12-18", "2026-12-01", null, null, null),
        HttpStatus.BAD_REQUEST,
        BillRules.RANGE);
    assertStatus(
        () -> service.list("1", "25", null, null, null, "shop", null, null),
        HttpStatus.BAD_REQUEST,
        BillRules.CHANNEL);
    assertStatus(
        () -> service.list("1", "25", null, null, null, null, "cheque", null),
        HttpStatus.BAD_REQUEST,
        BillRules.TENDER);
    assertStatus(
        () -> service.list("1", "25", null, null, null, null, null, "owing"),
        HttpStatus.BAD_REQUEST,
        BillRules.SETTLEMENT);
  }

  @Test
  void listDropsAMissingRowAndCapsTheTotal() {
    owner();
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(null);
    assertThat(service.list(null, null, null, null, null, null, null, null).bills()).isEmpty();
    UUID missingSale = UUID.randomUUID();
    UUID missingReturn = UUID.randomUUID();
    SaleReturn orphan =
        SaleReturn.create(
            pharmacyId, UUID.randomUUID(), "RET-009", new BigDecimal("1.00"), accountId, NOW);
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(
            List.of(
                new Object[] {"sale", missingSale.toString()},
                new Object[] {"return", missingReturn.toString()},
                new Object[] {"return", orphan.getId().toString()}));
    when(bills.countPapers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any()))
        .thenReturn(Long.MAX_VALUE);
    when(bills.findByPharmacyIdAndIdIn(eq(pharmacyId), any())).thenReturn(List.of());
    when(returns.findByPharmacyIdAndIdIn(eq(pharmacyId), any())).thenReturn(List.of(orphan));
    when(returnLines.qtyByReturn(eq(pharmacyId), any())).thenReturn(null);
    BillingService.BillList list = service.list(null, null, null, null, null, null, null, null);
    assertThat(list.bills()).isEmpty();
    assertThat(list.total()).isEqualTo(Integer.MAX_VALUE);
    assertThat(service.export(null, null, null, null, null, null))
        .startsWith("channel,number,customer,phone,tender,soldAt,items,payable\n");
    assertThat(
            service
                .list(
                    null, null, null, null, null, null, null, null, "2026-12-13T04:30:00Z|INV-0001")
                .bills())
        .isEmpty();
    assertThatThrownBy(() -> service.list(null, null, null, null, null, null, null, null, "bad"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(
            () ->
                service.list(
                    null, null, null, null, null, null, null, null, "not-an-instant|INV-0001"))
        .isInstanceOf(ApiException.class);
    assertThat(service.list(null, null, null, null, null, null, null, null, "  ").bills())
        .isEmpty();
    assertThatThrownBy(
            () -> service.list(null, null, null, null, null, null, null, null, "|INV-0001"))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(
            () ->
                service.list(
                    null, null, null, null, null, null, null, null, "2026-12-13T04:30:00Z|"))
        .isInstanceOf(ApiException.class);
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(
            List.<Object[]>of(
                new Object[] {
                  "sale", UUID.randomUUID(), Instant.parse("2026-12-13T04:30:00Z"), "INV-0001"
                }));
    assertThat(service.list(null, null, null, null, null, null, null, null).nextCursor())
        .isEqualTo("2026-12-13T04:30:00Z|INV-0001");
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(List.<Object[]>of(new Object[] {"sale", UUID.randomUUID(), null, "INV-0001"}));
    assertThat(service.list(null, null, null, null, null, null, null, null).nextCursor()).isNull();
    when(bills.papers(
            any(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(), anyInt(), any(),
            anyInt(), any(), anyInt(), any(), anyInt(), any(), any(), anyInt(), anyLong()))
        .thenReturn(
            List.<Object[]>of(
                new Object[] {
                  "sale", UUID.randomUUID(), Instant.parse("2026-12-13T04:30:00Z"), null
                }));
    assertThat(service.list(null, null, null, null, null, null, null, null).nextCursor()).isNull();
  }

  @Test
  void aReturnPutsFreeUnitsBackBeforePaid() {
    owner();
    PricedLine pricedLine =
        new PricedLine(
            0,
            "med-a",
            "Para",
            null,
            "B1",
            "2027-06",
            3,
            new BigDecimal("10.00"),
            new BigDecimal("10.00"),
            0,
            BigDecimal.ZERO,
            null,
            null,
            new BigDecimal("30.00"));
    Priced priced =
        new Priced(
            "Ada",
            "9999999999",
            "cash",
            null,
            null,
            "none",
            BigDecimal.ZERO,
            new BigDecimal("30.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("30.00"),
            List.of(pricedLine));
    Bill bill =
        Bill.create(pharmacyId, "INV-0001", "counter", null, priced, "bill-1", accountId, NOW);
    BillLine line =
        BillLine.create(pharmacyId, bill.getId(), pricedLine, new BigDecimal("10.00"), null, 1, 2);
    when(bills.findByPharmacyIdAndNumber(pharmacyId, "INV-0001")).thenReturn(Optional.of(bill));
    when(billLines.findByBillIdOrderByPositionAsc(bill.getId())).thenReturn(List.of(line));
    when(returns.codes(any())).thenReturn(List.of()).thenReturn(List.of("RET-001"));
    service.refund("INV-0001", null, json("{\"lines\":[{\"position\":0,\"qty\":1}]}"));
    service.refund("INV-0001", null, json("{\"lines\":[{\"position\":0,\"qty\":2}]}"));
    verify(moves).move(pharmacyId, "med-a", "B1", 1, true, 0, 1, "RET-001", accountId, NOW);
    verify(moves).move(pharmacyId, "med-a", "B1", 2, true, 1, 1, "RET-002", accountId, NOW);
  }

  private Bill savedBill() {
    PricedLine pricedLine =
        new PricedLine(
            0,
            "med-a",
            "Para",
            null,
            "B1",
            "2027-06",
            1,
            new BigDecimal("30.00"),
            new BigDecimal("30.00"),
            12,
            new BigDecimal("0.00"),
            null,
            null,
            new BigDecimal("30.00"));
    Priced priced =
        new Priced(
            "Ada",
            "9999999999",
            "cash",
            null,
            null,
            "none",
            new BigDecimal("0.00"),
            new BigDecimal("30.00"),
            new BigDecimal("0.00"),
            new BigDecimal("0.00"),
            new BigDecimal("30.00"),
            List.of(pricedLine));
    Bill bill =
        Bill.create(pharmacyId, "INV-0009", "counter", null, priced, "race", accountId, NOW);
    storedLines.clear();
    storedLines.add(BillLine.create(pharmacyId, bill.getId(), pricedLine, new BigDecimal("10.00")));
    return bill;
  }

  private static ShelfBatch shelf(String expiry, String online) {
    return new ShelfBatch(
        "med-a",
        "Para",
        "Paracetamol",
        false,
        "B1",
        expiry,
        5,
        new BigDecimal("10.00"),
        new BigDecimal("30.00"),
        12,
        online == null ? null : new BigDecimal(online));
  }

  private Pharmacy pharmacy() {
    Pharmacy row = new Pharmacy(pharmacyId, accountId, NOW);
    row.applyInvoice(
        new Pharmacy.InvoiceDraft(
            "classic",
            "#1B3D29",
            "TAX INVOICE",
            "INV-",
            "Authorised signatory",
            "",
            false,
            "",
            true,
            false),
        false,
        NOW);
    return row;
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of());
  }

  private void signIn(AccountKind kind, String status, List<String> permissions) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, false, false, status, permissions, List.of()));
  }

  private static JsonNode json(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static String tender(String tender, boolean present, String reference) {
    String ref = present ? ",\"tenderReference\":\"" + reference + "\"" : "";
    return "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\""
        + tender
        + "\""
        + ref
        + ",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1}]}";
  }

  private static String cash(int qty) {
    return "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":"
        + qty
        + "}]}";
  }

  private static String percent() {
    return "{\"patientName\":\"Ada\",\"patientPhone\":\"9999999999\",\"tender\":\"cash\",\"lines\":[{\"productId\":\"med-a\",\"batchNo\":\"B1\",\"qty\":1,\"discount\":{\"type\":\"percent\",\"value\":\"11.00\"}}]}";
  }

  private static void assertStatus(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
      HttpStatus status,
      String message) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(thrown -> ((ApiException) thrown).getStatus())
        .isEqualTo(status);
  }
}
