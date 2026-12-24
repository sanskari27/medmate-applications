package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.StockDigestSweep;
import jakarta.persistence.EntityManagerFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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

  @Test
  void aRiderWhoNeverReadTheProfileCanSaveIt() throws Exception { // fix round 2, older fault
    Login rider = login("rider");
    Reply saved = profile(rider, "name", "Asha", false);
    assertThat(saved.status()).as("%s", saved.body()).isEqualTo(200);
    assertThat(saved.body().at("/data/name").asText()).isEqualTo("Asha");
    // A wrong value opens nothing and sends no file.
    Login wrong = login("rider");
    assertThat(profile(wrong, "email", "no address", true).status()).isEqualTo(400);
    verify(documents, never()).put(any(), startsWith(wrong.id().toString()), any(), any());
  }

  /** The files go to a store outside, and the app sends the state of the rider all the time. */
  @Test
  void anUploadOfARiderHoldsNoLock() throws Exception { // fix round 2, N3
    Login rider = rider();
    List<Boolean> open = new ArrayList<>();
    List<Reply> beside = new ArrayList<>();
    doAnswer(
            invocation -> {
              open.add(TransactionSynchronizationManager.isActualTransactionActive());
              beside.add(
                  call(
                      "POST",
                      "/api/v1/rider/presence",
                      Map.of("online", beside.isEmpty()),
                      rider.token()));
              return invocation.callRealMethod();
            })
        .when(documents)
        .put(any(), startsWith(rider.id().toString()), any(), any());
    Reply saved = profile(rider, "name", "Asha", true);
    assertThat(saved.status()).as("%s", saved.body()).isEqualTo(200);
    assertThat(open).containsExactly(false, false);
    assertThat(count(beside, 200)).isEqualTo(2);
    assertThat(saved.body().at("/data/documents/pan").asBoolean()).isTrue();
    assertThat(saved.body().at("/data/photos")).hasSize(1);
    // What the rider did meanwhile stays.
    assertThat(saved.body().at("/data/online").asBoolean()).isFalse();
    assertThat(raw(saved.body().at("/data/photos/0/url").asText(), rider.token())).isEqualTo(200);
  }

  /** The rules are checked again with the row of now, and the new files are taken away. */
  @Test
  void aFileThatCameTooLateIsNotSaved() throws Exception { // fix round 2, N3
    Login rider = rider();
    List<String> keys = new ArrayList<>();
    doAnswer(
            invocation -> {
              // The same rider sent this document from another phone a moment earlier.
              jdbc.update(
                  "insert into rider_document (id, account_id, slot, object_key, content_type,"
                      + " file_name) values (?, ?, 'pan', 'first', 'image/png', 'p.png')"
                      + " on conflict do nothing",
                  UUID.randomUUID(),
                  rider.id());
              keys.add((String) invocation.callRealMethod());
              return keys.get(keys.size() - 1);
            })
        .when(documents)
        .put(any(), startsWith(rider.id().toString()), any(), any());
    assertThat(profile(rider, "name", "Late", true).status()).isEqualTo(409);
    assertThat(text("select object_key from rider_document where account_id = ?", rider.id()))
        .isEqualTo("first");
    assertThat(text("select name from rider_profile where account_id = ?", rider.id()))
        .isEqualTo("Launch Rider");
    assertThat(number("select count(*) from rider_photo where account_id = ?", rider.id()))
        .isZero();
    assertThat(keys).hasSize(2).allSatisfy(key -> assertThat(documents.get(key)).isEmpty());
  }

  /** What the rider app sends: one field, and with files a PAN card and one photo. */
  private Reply profile(Login rider, String field, String value, boolean files) throws Exception {
    String part = "\r\n--cut\r\nContent-Disposition: form-data; name=\"";
    String png = ".png\"\r\nContent-Type: image/png\r\n\r\n\u0089PNG\r\n\u001a\n";
    String body =
        part
            + field
            + "\"\r\n\r\n"
            + value
            + (files
                ? part
                    + "panDocument\"; filename=\"p"
                    + png
                    + part
                    + "photos\"; filename=\"f"
                    + png
                    + part
                    + "photoLatitudes\"\r\n\r\n12.97"
                    + part
                    + "photoLongitudes\"\r\n\r\n77.59"
                : "")
            + "\r\n--cut--\r\n";
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/rider/profile"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "multipart/form-data; boundary=cut")
                    .header("Authorization", "Bearer " + rider.token())
                    .PUT(
                        HttpRequest.BodyPublishers.ofString(
                            body.substring(2), StandardCharsets.ISO_8859_1))
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    return new Reply(response.statusCode(), json.readTree(response.body()));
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
