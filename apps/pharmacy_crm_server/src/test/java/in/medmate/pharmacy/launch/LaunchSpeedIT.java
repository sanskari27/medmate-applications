package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.StockDigestSweep;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Work must follow the size of the answer and not the size of the shop. */
class LaunchSpeedIT extends LaunchIT {

  @Autowired
  @Qualifier("entityManagerFactory")
  EntityManagerFactory factory;

  @Autowired
  @Qualifier("catalogEntityManagerFactory")
  EntityManagerFactory catalog;

  @Autowired StockDigestSweep digest;
  @MockitoSpyBean DocumentStore documents;

  private Statistics statistics;

  @Autowired ScheduledAnnotationBeanPostProcessor jobs;

  @BeforeEach
  void count() {
    // The sweeps read orders and riders on their own threads and would be counted here.
    jobs.getScheduledTasks().forEach(ScheduledTask::cancel);
    statistics = factory.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
  }

  @Test
  void theInventoryPageReadsWithoutWriting() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    shelf(shop, 300);
    Statistics lookups = catalog.unwrap(SessionFactory.class).getStatistics();
    lookups.setStatisticsEnabled(true);
    lookups.clear();
    statistics.clear();
    Reply page = call("GET", "/pharmacy/inventory?page=1&size=20", null, owner.token());
    assertThat(page.status()).as("%s", page.body()).isEqualTo(200);
    assertThat(page.body().path("data").path("total").asInt()).isEqualTo(300);
    assertThat(statistics.getPrepareStatementCount()).isLessThan(12);
    assertThat(statistics.getEntityUpdateCount()).isZero();
    assertThat(lookups.getPrepareStatementCount()).isZero();
  }

  @Test
  void aSaleLoadsOnlyWhatIsSold() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    shelf(shop, 300);
    String product = stock(shop, 10);
    statistics.clear();
    Reply sold = sell(owner, product);
    assertThat(sold.status()).as("%s", sold.body()).isEqualTo(201);
    assertThat(statistics.getEntityLoadCount()).isLessThan(20);
  }

  @Test
  void acceptingAnOrderLoadsOnlyWhatIsOrdered() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    shelf(shop, 300);
    String product = stock(shop, 10);
    UUID order =
        placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", product, 1, "15.00");
    statistics.clear();
    Reply accepted =
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token());
    assertThat(accepted.status()).as("%s", accepted.body()).isEqualTo(200);
    assertThat(statistics.getEntityLoadCount()).isLessThan(40);
  }

  @Test
  void theDashboardLeavesOldPaidBillsAlone() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    for (int at = 0; at < 200; at++) {
      bill(shop, "OLD-" + at, "cash", "10.00", "10.00");
    }
    bill(shop, "DUE-1", "udhaar", "70.00", "0.00");
    statistics.clear();
    Reply home = call("GET", "/pharmacy/dashboard?range=7d", null, owner.token());
    assertThat(home.status()).as("%s", home.body()).isEqualTo(200);
    assertThat(home.body().at("/data/dues/patients").asText()).isEqualTo("70.00");
    assertThat(statistics.getEntityLoadCount()).isLessThan(20);
  }

  @Test
  void theMorningDigestReadsStockAndNotSales() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    stock(shop, 0);
    for (int at = 0; at < 50; at++) {
      bill(shop, "OLD-" + at, "cash", "10.00", "10.00");
    }
    // The job keeps its lock for a minute, also across test runs on one database.
    jdbc.update("delete from shedlock where name = 'pharmacyStockDigest'");
    statistics.clear();
    digest.sweep();
    assertThat(
            statistics
                .getEntityStatistics("in.medmate.pharmacy.domain.billing.Bill")
                .getLoadCount())
        .isZero();
    assertThat(
            number(
                "select count(*) from pharmacy_notification where pharmacy_id = ? and type ="
                    + " 'stock_out'",
                shop))
        .isEqualTo(1);
  }

  @Test
  void aLongOrderListNeedsAFixedNumberOfQueries() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    for (int at = 0; at < 20; at++) {
      placed(login("customer").id(), null, shop, "CONFIRMATION_PENDING", "p1", 1, "15.00");
    }
    statistics.clear();
    Reply list = call("GET", "/api/v1/pharmacy/online-orders", null, owner.token());
    assertThat(list.body().at("/data/orders")).as("%s", list.body()).hasSize(20);
    assertThat(statistics.getPrepareStatementCount()).isLessThan(25);
  }

  @Test
  void aPrescriptionDownloadHoldsNoDatabaseConnection() throws Exception {
    Login customer = login("customer");
    UUID upload = UUID.randomUUID();
    String key = documents.put(customer.id(), "launch/" + upload, new byte[] {1}, "image/png");
    jdbc.update(
        "insert into prescription_upload (id, account_id, file_name, content_type, object_key,"
            + " status, created_at) values (?, ?, 'rx.png', 'image/png', ?, 'pending', now())",
        upload,
        customer.id(),
        key);
    List<Boolean> open = new ArrayList<>();
    doAnswer(
            invocation -> {
              open.add(TransactionSynchronizationManager.isActualTransactionActive());
              return invocation.callRealMethod();
            })
        .when(documents)
        .get(any());
    assertThat(raw("/api/v1/customer/prescription-uploads/" + upload + "/file", customer.token()))
        .isEqualTo(200);
    UUID order =
        placed(
            customer.id(),
            null,
            pharmacy(login("pharmacy").id()),
            "PRESCRIPTION_PENDING",
            "p1",
            1,
            "15.00");
    jdbc.update("update customer_order set prescription_upload_id = ? where id = ?", upload, order);
    jdbc.update(
        "update customer_order_line set requires_prescription = true where order_id = ?", order);
    assertThat(
            raw("/api/v1/admin/order-prescriptions/" + order + "/file/0", login("admin").token()))
        .isEqualTo(200);
    assertThat(open).hasSize(2).containsOnly(false);
  }

  private Reply sell(Login owner, String product) {
    return call(
        "POST",
        "/pharmacy/bills",
        Map.of(
            "patientName", "Asha",
            "patientPhone", "9800011122",
            "tender", "cash",
            "lines", List.of(Map.of("productId", product, "batchNo", "B1", "qty", 1))),
        owner.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private void shelf(UUID shop, int size) {
    for (int at = 0; at < size; at++) {
      stock(shop, 5);
    }
  }

  private void bill(UUID shop, String number, String tender, String payable, String paid) {
    jdbc.update(
        "insert into bill (id, pharmacy_id, number, idempotency_key, channel, patient_name,"
            + " patient_phone, tender, subtotal, discount, fee, extra_type, extra_value, payable,"
            + " paid, actor_account_id, sold_at) values (?, ?, ?, ?, 'counter', 'Asha', '9800011122', ?, ?::numeric, 0,"
            + " 0, 'none', 0, ?::numeric, ?::numeric, (select owner_account_id from pharmacy where id = ?),"
            + " now() - interval '2 years')",
        UUID.randomUUID(),
        shop,
        number,
        number,
        tender,
        payable,
        payable,
        paid,
        shop);
  }
}
