package in.medmate.pharmacy_server.customer.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.web.Current;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "identity-it"})
public class ProfileController {

    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/api/v1/customer/profile")
    public ProfileViews.ProfileResponse read(Authentication authentication) {
        return profiles.read(Current.require(authentication));
    }

    @PutMapping("/api/v1/customer/profile")
    public ProfileViews.ProfileResponse save(Authentication authentication, @RequestBody JsonNode body) {
        return profiles.save(Current.require(authentication), body);
    }

    @PostMapping("/api/v1/customer/profile/delete")
    public void delete(Authentication authentication) {
        profiles.delete(Current.require(authentication));
    }

    @PostMapping("/api/v1/customer/partner-interest")
    public ProfileViews.InterestResponse interest(Authentication authentication, @RequestBody JsonNode body) {
        return profiles.interest(Current.require(authentication), body);
    }

    @GetMapping("/api/v1/customer/privacy")
    public ProfileViews.PrivacyResponse readPrivacy(Authentication authentication) {
        return profiles.readPrivacy(Current.require(authentication));
    }

    @PutMapping("/api/v1/customer/privacy")
    public ProfileViews.PrivacyResponse savePrivacy(Authentication authentication, @RequestBody JsonNode body) {
        return profiles.savePrivacy(Current.require(authentication), body);
    }
}
