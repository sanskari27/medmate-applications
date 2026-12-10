package in.medmate.clinic_server.identity;

import java.util.UUID;

public record AccountPrincipal(
        UUID id,
        String phone,
        AccountType accountType,
        String displayName,
        boolean disabled,
        UUID clinicId,
        ClinicRole clinicRole,
        VerificationStatus verificationStatus,
        boolean pinSet) {}
