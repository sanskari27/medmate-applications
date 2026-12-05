package in.medmate.pharmacy_server.notifications.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.web.Current;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
public class PushTokenController {

    private final PushTokenService tokens;

    public PushTokenController(PushTokenService tokens) {
        this.tokens = tokens;
    }

    @PutMapping("/api/v1/customer/push-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveCustomer(Authentication authentication, @RequestBody JsonNode body) {
        tokens.save(Current.require(authentication), AccountType.CUSTOMER, body);
    }

    @DeleteMapping("/api/v1/customer/push-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCustomer(Authentication authentication, @RequestBody JsonNode body) {
        tokens.delete(Current.require(authentication), AccountType.CUSTOMER, body);
    }

    @PutMapping("/api/v1/rider/push-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRider(Authentication authentication, @RequestBody JsonNode body) {
        tokens.save(Current.require(authentication), AccountType.RIDER, body);
    }

    @DeleteMapping("/api/v1/rider/push-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRider(Authentication authentication, @RequestBody JsonNode body) {
        tokens.delete(Current.require(authentication), AccountType.RIDER, body);
    }
}
