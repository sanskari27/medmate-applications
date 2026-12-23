package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class LaunchPrescriptionIT extends LaunchIT {

  @Autowired DocumentStore documents;

  @Test
  void anApprovalCoversOnlyTheMedicinesOnThePrescription() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String approved = medicine(shop, 10);
    Login customer = shopper(shop, medicine(shop, 10), 1);
    attach(customer, approved(customer, approved, 5));
    assertThat(status(checkout(customer, "other-medicine"))).isEqualTo("PRESCRIPTION_PENDING");
  }

  @Test
  void anApprovalIsUsedUpByTheOrdersMadeWithIt() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    String product = medicine(shop, 10);
    Login customer = shopper(shop, product, 2);
    UUID upload = approved(customer, product, 2);
    attach(customer, upload);
    assertThat(status(checkout(customer, "first"))).isEqualTo("CONFIRMATION_PENDING");
    fill(customer, shop, product, 1);
    attach(customer, upload);
    assertThat(status(checkout(customer, "second"))).isEqualTo("PRESCRIPTION_PENDING");
  }

  @Test
  void aMedicineThatOnlyTheShopMarksStillNeedsAPrescription() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login customer = shopper(shop, medicine(shop, 10), 1);
    assertThat(checkout(customer, "no-prescription").status()).isEqualTo(409);
  }

  @Test
  void aCounterSaleOfAPrescriptionMedicineNamesTheDoctor() throws Exception {
    Login owner = login("pharmacy");
    String product = medicine(pharmacy(owner.id()), 10);
    assertThat(sell(owner, product, "").status()).isEqualTo(400);
    Reply sold = sell(owner, product, "Dr Rao");
    assertThat(sold.status()).as("%s", sold.body()).isEqualTo(201);
    Reply register = call("GET", "/pharmacy/reports/prescription-register", null, owner.token());
    assertThat(register.status()).as("%s", register.body()).isEqualTo(200);
    assertThat(register.body().toString()).contains("Dr Rao", "Asha", "9800011122", "B1");
  }

  @Test
  void anOnlineBillNamesTheDoctorAndTheShopCanReadThePrescription() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = medicine(shop, 10);
    Login customer = login("customer");
    UUID upload = approved(customer, product, 1);
    UUID order = placed(customer.id(), null, shop, "CONFIRMATION_PENDING", product, 1, "15.00");
    jdbc.update("update customer_order set prescription_upload_id = ? where id = ?", upload, order);
    jdbc.update(
        "update customer_order_line set requires_prescription = true where order_id = ?", order);
    String file = "/api/v1/pharmacy/online-orders/" + order + "/prescription/1";
    assertThat(raw(file, owner.token())).isEqualTo(200);
    Login other = login("pharmacy");
    pharmacy(other.id());
    assertThat(raw(file, other.token())).isEqualTo(404);
    assertThat(
            number(
                "select count(*) from health_access_log where actor_account_id = ? and record_id ="
                    + " ? and subject_account_id = ?",
                owner.id(),
                upload.toString(),
                customer.id()))
        .isEqualTo(1);
    Reply accepted =
        call(
            "POST",
            "/api/v1/pharmacy/online-orders/" + order + "/decision",
            Map.of("decision", "accept"),
            owner.token());
    assertThat(accepted.status()).as("%s", accepted.body()).isEqualTo(200);
    assertThat(text("select prescribed_by from bill where order_id = ?", order))
        .isEqualTo("Dr Sen");
    assertThat(text("select prescription_number from bill where order_id = ?", order)).isNotBlank();
  }

  @Test
  void aDispensedPrescriptionStaysWhenTheCustomerLeaves() throws Exception {
    Login owner = login("pharmacy");
    UUID shop = pharmacy(owner.id());
    String product = medicine(shop, 10);
    Login customer = login("customer");
    UUID used = approved(customer, product, 1);
    UUID unused = approved(customer, product, 1);
    UUID order = placed(customer.id(), null, shop, "DELIVERED", product, 1, "15.00");
    jdbc.update("update customer_order set prescription_upload_id = ? where id = ?", used, order);
    assertThat(call("DELETE", "/api/v1/customer/profile", null, customer.token()).status())
        .isEqualTo(200);
    assertThat(number("select count(*) from prescription_upload where id = ?", unused)).isZero();
    assertThat(raw("/api/v1/pharmacy/online-orders/" + order + "/prescription/1", owner.token()))
        .isEqualTo(200);
  }

  @Test
  void theReviewerSeesEveryPageAndNamesTheDoctor() throws Exception {
    UUID shop = pharmacy(login("pharmacy").id());
    Login admin = login("admin");
    String product = medicine(shop, 10);
    Login customer = login("customer");
    UUID upload = approved(customer, product, 1);
    jdbc.update(
        "update prescription_upload set status = 'pending', reviewer_account_id = null, reviewed_at"
            + " = null, expires_on = null, prescribed_by = null where id = ?",
        upload);
    UUID order = placed(customer.id(), null, shop, "PRESCRIPTION_PENDING", product, 1, "15.00");
    jdbc.update("update customer_order set prescription_upload_id = ? where id = ?", upload, order);
    jdbc.update(
        "update customer_order_line set requires_prescription = true where order_id = ?", order);
    String path = "/api/v1/admin/order-prescriptions/" + order;
    Reply shown = call("GET", path, null, admin.token());
    assertThat(shown.body().path("data").path("prescriptionPages").asInt()).isEqualTo(2);
    assertThat(raw(path + "/file/1", admin.token())).isEqualTo(200);
    assertThat(raw(path + "/file/2", admin.token())).isEqualTo(404);
    assertThat(
            call("POST", path + "/decision", Map.of("decision", "approve"), admin.token()).status())
        .isEqualTo(400);
    Reply decided =
        call(
            "POST",
            path + "/decision",
            Map.of("decision", "approve", "prescribedBy", "Dr Iyer"),
            admin.token());
    assertThat(decided.status()).as("%s", decided.body()).isEqualTo(200);
    assertThat(text("select prescribed_by from prescription_upload where id = ?", upload))
        .isEqualTo("Dr Iyer");
    // The doctor is already known, so the next decision does not need the name again.
    for (Map<String, String> known :
        List.of(
            Map.of("decision", "approve"), Map.of("decision", "approve", "prescribedBy", " "))) {
      jdbc.update("update customer_order set status = 'PRESCRIPTION_PENDING' where id = ?", order);
      ready(call("POST", path + "/decision", known, admin.token()));
    }
    assertThat(text("select prescribed_by from prescription_upload where id = ?", upload))
        .isEqualTo("Dr Iyer");
  }

  private Reply sell(Login owner, String product, String doctor) {
    return call(
        "POST",
        "/pharmacy/bills",
        Map.of(
            "patientName", "Asha",
            "patientPhone", "9800011122",
            "tender", "cash",
            "prescribedBy", doctor,
            "lines", List.of(Map.of("productId", product, "batchNo", "B1", "qty", 1))),
        owner.token(),
        "Idempotency-Key",
        UUID.randomUUID().toString());
  }

  private String medicine(UUID shop, int qty) {
    String product = stock(shop, qty);
    jdbc.update(
        "update inventory_product set prescription_required = true where product_id = ?", product);
    return product;
  }

  /** A checked prescription of two pages. */
  private UUID approved(Login customer, String product, int qty) {
    UUID id = UUID.randomUUID();
    UUID reviewer = UUID.randomUUID();
    jdbc.update(
        "insert into account (id, phone, account_type, display_name, disabled, created_at)"
            + " values (?, ?, 'admin', 'Reviewer', false, now())",
        reviewer,
        "+91" + phone());
    byte[] page = {1, 2, 3};
    String key = documents.put(customer.id(), "launch/" + id, page, "image/png");
    String second = documents.put(customer.id(), "launch/" + id + "/1", page, "image/png");
    jdbc.update(
        "insert into prescription_upload (id, account_id, file_name, content_type, object_key,"
            + " status, reviewer_account_id, reviewed_at, expires_on, created_at, prescribed_by)"
            + " values (?, ?, 'rx.png', 'image/png', ?, 'approved', ?, now(), current_date + 30,"
            + " now(), 'Dr Sen')",
        id,
        customer.id(),
        key,
        reviewer);
    List<String> keys = List.of(key, second);
    for (int at = 0; at < keys.size(); at++) {
      jdbc.update(
          "insert into prescription_upload_page (id, upload_id, page_index, file_name,"
              + " content_type, object_key) values (?, ?, ?, 'rx.png', 'image/png', ?)",
          UUID.randomUUID(),
          id,
          at,
          keys.get(at));
    }
    jdbc.update(
        "insert into prescription_upload_line (id, upload_id, product_id, name, qty) values (?, ?,"
            + " ?, 'Medicine', ?)",
        UUID.randomUUID(),
        id,
        product,
        qty);
    return id;
  }

  private void attach(Login customer, UUID upload) {
    ready(
        call(
            "PUT",
            "/api/v1/customer/cart/prescription",
            Map.of("prescriptionUploadId", upload),
            customer.token()));
  }

  private static String status(Reply reply) {
    assertThat(reply.status()).as("%s", reply.body()).isEqualTo(200);
    return reply.body().path("data").path("orders").path(0).path("status").asText();
  }
}
