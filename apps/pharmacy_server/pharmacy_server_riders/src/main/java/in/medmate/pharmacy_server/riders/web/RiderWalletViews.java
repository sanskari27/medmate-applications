package in.medmate.pharmacy_server.riders.web;

import java.util.List;
import java.util.UUID;

public final class RiderWalletViews {

    private RiderWalletViews() {}

    public record WalletResponse(int balance) {}

    public record Entry(UUID id, int amount, String kind, UUID orderId, UUID cashoutId, String createdAt) {}

    public record EntriesResponse(List<Entry> entries) {}

    public record CashoutResponse(
            UUID id,
            int amount,
            int balance,
            String status,
            String payoutKind,
            String accountHolder,
            String accountNumber,
            String ifsc,
            String upiId) {}
}
