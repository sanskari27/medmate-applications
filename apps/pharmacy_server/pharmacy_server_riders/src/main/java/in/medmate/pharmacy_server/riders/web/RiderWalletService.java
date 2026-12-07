package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.riders.RiderAccess;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.RiderWalletRules;
import in.medmate.pharmacy_server.riders.store.RiderStore;
import in.medmate.pharmacy_server.riders.store.RiderWalletStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class RiderWalletService {

    private final RiderWalletStore wallets;
    private final RiderStore riders;
    private final Clock clock;

    public RiderWalletService(RiderWalletStore wallets, RiderStore riders, Clock clock) {
        this.wallets = wallets;
        this.riders = riders;
        this.clock = clock;
    }

    @Transactional
    public RiderWalletViews.WalletResponse read(AccountPrincipal actor) {
        requireRider(actor);
        return new RiderWalletViews.WalletResponse(open(actor.id()).balance());
    }

    @Transactional
    public RiderWalletViews.EntriesResponse entries(AccountPrincipal actor) {
        requireRider(actor);
        open(actor.id());
        List<RiderWalletViews.Entry> rows =
                wallets.list(actor.id()).stream().map(RiderWalletService::entry).toList();
        return new RiderWalletViews.EntriesResponse(rows);
    }

    @Transactional
    public void creditEarn(UUID riderId, UUID orderId, int amount) {
        if (riderId == null || orderId == null || amount <= 0) {
            return;
        }
        Instant now = clock.instant();
        wallets.ensure(riderId, now);
        wallets.lock(riderId);
        if (wallets.insertEarn(UUID.randomUUID(), riderId, amount, orderId, now)) {
            wallets.addBalance(riderId, amount);
        }
    }

    @Transactional
    public RiderWalletViews.CashoutResponse cashout(AccountPrincipal actor, JsonNode body) {
        requireRider(actor);
        RiderRules.Onboarding payout =
                riders.find(actor.id()).map(RiderStore.ProfileRow::onboarding).orElse(null);
        String payoutProblem = RiderWalletRules.payoutProblem(payout);
        if (payoutProblem != null || payout == null) {
            throw bad(payoutProblem == null ? RiderWalletRules.PAYOUT_REQUIRED : payoutProblem);
        }
        Instant now = clock.instant();
        wallets.ensure(actor.id(), now);
        int balance = wallets.lock(actor.id());
        RiderWalletRules.Cashout requested = RiderWalletRules.cashout(body, balance);
        if (requested.problem() != null) {
            throw bad(requested.problem());
        }
        UUID cashoutId = UUID.randomUUID();
        boolean bank = "bank".equals(payout.payoutKind());
        wallets.insertCashout(
                cashoutId,
                actor.id(),
                requested.amount(),
                payout.payoutKind(),
                bank ? payout.accountHolder() : null,
                bank ? payout.accountNumber() : null,
                bank ? payout.ifsc() : null,
                bank ? null : payout.upiId(),
                now);
        wallets.insertCashoutEntry(UUID.randomUUID(), actor.id(), -requested.amount(), cashoutId, now);
        wallets.addBalance(actor.id(), -requested.amount());
        return new RiderWalletViews.CashoutResponse(
                cashoutId,
                requested.amount(),
                balance - requested.amount(),
                RiderWalletRules.REQUESTED,
                payout.payoutKind(),
                bank ? payout.accountHolder() : null,
                bank ? payout.accountNumber() : null,
                bank ? payout.ifsc() : null,
                bank ? null : payout.upiId());
    }

    private RiderWalletStore.WalletRow open(UUID riderId) {
        Instant now = clock.instant();
        wallets.ensure(riderId, now);
        return wallets.find(riderId).orElseThrow(() -> new IllegalStateException("Wallet could not be opened"));
    }

    private static RiderWalletViews.Entry entry(RiderWalletStore.EntryRow row) {
        return new RiderWalletViews.Entry(
                row.id(),
                row.amount(),
                row.kind(),
                row.orderId(),
                row.cashoutId(),
                DateTimeFormatter.ISO_INSTANT.format(row.createdAt()));
    }

    private static void requireRider(AccountPrincipal actor) {
        if (actor == null) {
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", "Sign in is required");
        }
        if (!RiderAccess.allowed(actor)) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "Rider access is required");
        }
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }
}
