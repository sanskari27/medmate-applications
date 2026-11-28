package in.medmate.pharmacy_server.customer.web;

import java.util.List;

public final class ProfileViews {

    private ProfileViews() {}

    public record ProfileResponse(
            String displayName,
            String email,
            String birthday,
            String gender,
            String bloodGroup,
            List<String> allergies,
            String allergyNote,
            String emergencyName,
            String emergencyPhone) {}

    public record InterestResponse(String id) {}
}
