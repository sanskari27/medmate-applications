package in.medmate.clinic_server.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile({"local", "prod", "it"})
public class UsersController {

    private final UserService users;

    public UsersController(UserService users) {
        this.users = users;
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public IdentityResponses.Account create(
            Authentication authentication, @Valid @RequestBody CreateUserRequest request) {
        return users.create(
                Current.require(authentication),
                request.displayName(),
                request.email(),
                request.phone(),
                request.role());
    }

    public record CreateUserRequest(
            @NotBlank String displayName, @NotBlank String email, @NotBlank String phone, @NotBlank String role) {}
}
