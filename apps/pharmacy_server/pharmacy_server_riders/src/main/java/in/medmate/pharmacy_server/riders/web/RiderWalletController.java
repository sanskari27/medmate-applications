package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.web.Current;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
public class RiderWalletController {

    private final RiderWalletService wallets;

    public RiderWalletController(RiderWalletService wallets) {
        this.wallets = wallets;
    }

    @GetMapping("/api/v1/rider/wallet")
    public RiderWalletViews.WalletResponse read(Authentication authentication) {
        return wallets.read(Current.require(authentication));
    }

    @GetMapping("/api/v1/rider/wallet/entries")
    public RiderWalletViews.EntriesResponse entries(Authentication authentication) {
        return wallets.entries(Current.require(authentication));
    }

    @PostMapping("/api/v1/rider/wallet/cashout")
    public RiderWalletViews.CashoutResponse cashout(
            Authentication authentication, @RequestBody(required = false) JsonNode body) {
        return wallets.cashout(Current.require(authentication), body);
    }
}
