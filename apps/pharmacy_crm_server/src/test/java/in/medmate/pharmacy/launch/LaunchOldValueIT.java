package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.identity.OutletCommits;
import in.medmate.pharmacy.domain.identity.Pharmacy.InvoiceDraft;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.identity.PinCredentialRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Task 5, fix round 1, C1. Somebody who changes one value reads the row first. What another person
 * changes in between must stay, because an old block, PIN or bank account does harm.
 */
class LaunchOldValueIT extends LaunchIT {

  @Autowired private AccountRepository accounts;
  @Autowired private PharmacyRepository pharmacies;
  @Autowired private PinCredentialRepository pins;
  @Autowired private RiderProfileRepository riders;
  @Autowired private OutletCommits outlets;

  @Test
  void aSavedNameKeepsABlockANewNumberAndANewAddress() throws Exception {
    UUID id = login("customer").id();
    String phone = "+91" + phone();
    transactions.executeWithoutResult(
        state -> {
          accounts.findById(id).orElseThrow().setDisplayName("Asha");
          meanwhile(
              "update account set disabled = true, phone = ?, email = 'new@medmate.example'"
                  + " where id = ?",
              phone,
              id);
        });
    assertThat(
            jdbc.queryForMap(
                "select display_name, disabled, phone, email from account where id = ?", id))
        .isEqualTo(
            Map.of(
                "display_name",
                "Asha",
                "disabled",
                true,
                "phone",
                phone,
                "email",
                "new@medmate.example"));
  }

  @Test
  void aSwitchOfTheShopKeepsTheDecisionOfTheReview() throws Exception {
    UUID id = pharmacy(login("pharmacy").id());
    transactions.executeWithoutResult(
        state -> {
          pharmacies.findById(id).orElseThrow().takeOnlineOrders(false);
          meanwhile("update pharmacy set verification_status = 'rejected' where id = ?", id);
        });
    assertThat(text("select verification_status from pharmacy where id = ?", id))
        .isEqualTo("rejected");
  }

  @Test
  void aSignInKeepsThePinThatWasJustChanged() throws Exception {
    UUID id = login("pharmacy").id();
    jdbc.update(
        "insert into pin_credential (account_id, pin_hash, updated_at, failed_attempts)"
            + " values (?, 'old', now(), 2)",
        id);
    transactions.executeWithoutResult(
        state -> {
          pins.findById(id).orElseThrow().clearFailures();
          meanwhile("update pin_credential set pin_hash = 'new' where account_id = ?", id);
        });
    assertThat(text("select pin_hash from pin_credential where account_id = ?", id))
        .isEqualTo("new");
    assertThat(number("select failed_attempts from pin_credential where account_id = ?", id))
        .isZero();
  }

  @Test
  void aRiderWhoGoesOfflineKeepsTheBankDetailsAndTheReview() throws Exception {
    UUID id = rider().id();
    transactions.executeWithoutResult(
        state -> {
          riders.findById(id).orElseThrow().setOnline(false);
          meanwhile(
              "update rider_profile set upi_id = 'right@upi', verification_status = 'rejected'"
                  + " where account_id = ?",
              id);
        });
    assertThat(
            text(
                "select upi_id || ' ' || verification_status from rider_profile where account_id ="
                    + " ?",
                id))
        .isEqualTo("right@upi rejected");
  }

  /** The decision depends on the state, so this one waits for the review. */
  @Test
  void aStoppedRiderCannotGoOnlineAtTheSameMoment() throws Exception {
    Login rider = rider();
    jdbc.update("update rider_profile set online = false where account_id = ?", rider.id());
    CompletableFuture<Reply> online =
        transactions.execute(
            state -> {
              riders
                  .lock(rider.id())
                  .orElseThrow()
                  .review("rejected", "Stopped", null, Instant.now(), true);
              CompletableFuture<Reply> asked =
                  CompletableFuture.supplyAsync(
                      () ->
                          call(
                              "POST",
                              "/api/v1/rider/presence",
                              Map.of("online", true),
                              rider.token()));
              pause();
              return asked;
            });
    assertThat(online.join().status()).isGreaterThanOrEqualTo(400);
    assertThat(text("select online::text from rider_profile where account_id = ?", rider.id()))
        .isEqualTo("false");
  }

  /** A new signature must be looked at again, also when the last change is approved right now. */
  @Test
  void aChangeOfTheShopWaitsForTheReviewBesideADecision() throws Exception {
    UUID id = pharmacy(login("pharmacy").id());
    jdbc.update("update pharmacy set recheck_status = 'pending_compliance' where id = ?", id);
    InvoiceDraft draft =
        new InvoiceDraft("classic", "#112233", "Bill", "MM", "Sign", "", false, "", true, false);
    transactions
        .execute(
            state -> {
              pharmacies.lockById(id).orElseThrow().decide("approved", null, null);
              CompletableFuture<?> saved =
                  CompletableFuture.runAsync(
                      () -> outlets.saveInvoice(id, draft, List.of(), true, Instant.now()));
              pause();
              return saved;
            })
        .join();
    assertThat(text("select recheck_status from pharmacy where id = ?", id))
        .isEqualTo("pending_compliance");
  }

  @Test
  void aNameDoesNotReturnToADeletedAccount() throws Exception {
    for (int round = 0; round < 20; round++) {
      Login customer = login("customer");
      AtomicInteger turn = new AtomicInteger();
      together(
          2,
          () ->
              turn.getAndIncrement() == 0
                  ? call("DELETE", "/api/v1/customer/profile", null, customer.token())
                  : call(
                      "PUT",
                      "/api/v1/customer/profile",
                      Map.of("displayName", "Asha Rao"),
                      customer.token()));
      assertThat(
              number(
                  "select count(*) from account where id = ? and disabled and display_name is null",
                  customer.id()))
          .isEqualTo(1);
      assertThat(
              number("select count(*) from customer_profile where account_id = ?", customer.id()))
          .isZero();
    }
  }

  /** Another person, with a connection of its own. */
  private void meanwhile(String sql, Object... args) {
    CompletableFuture.runAsync(() -> jdbc.update(sql, args)).join();
  }

  /** Time for the other one to read the row, or to wait for it. */
  private static void pause() {
    try {
      Thread.sleep(400);
    } catch (InterruptedException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
