package in.medmate.clinic_server.identity;

import java.util.UUID;

public record AccountPrincipal(
        UUID id,
        AccountType accountType,
        UserRole role,
        String phone,
        String email,
        String displayName,
        UUID masterId,
        boolean pinConfigured,
        boolean disabled) {}
