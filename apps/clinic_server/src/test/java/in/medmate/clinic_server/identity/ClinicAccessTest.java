package in.medmate.clinic_server.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClinicAccessTest {

    @Test
    void pinLoginRequiresAnApprovedClinicOwnerOrStaffWithAPin() {
        assertThat(ClinicAccess.pinLogin(
                        AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, true, false))
                .isTrue();
        assertThat(ClinicAccess.pinLogin(
                        AccountType.CLINIC, ClinicRole.STAFF, VerificationStatus.APPROVED, true, false))
                .isTrue();
        assertThat(ClinicAccess.pinLogin(
                        AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, false, false))
                .isFalse();
        assertThat(ClinicAccess.pinLogin(AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, true, true))
                .isFalse();
        assertThat(ClinicAccess.pinLogin(AccountType.ADMIN, ClinicRole.OWNER, VerificationStatus.APPROVED, true, false))
                .isFalse();
    }

    @Test
    void onlyAnApprovedOwnerSetsOrResetsAPin() {
        assertThat(ClinicAccess.canSetPin(AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, false))
                .isTrue();
        assertThat(ClinicAccess.canSetPin(AccountType.CLINIC, ClinicRole.STAFF, VerificationStatus.APPROVED, false))
                .isFalse();
        assertThat(ClinicAccess.pinResetAllowed(
                        AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, true, false))
                .isTrue();
        assertThat(ClinicAccess.pinResetAllowed(
                        AccountType.CLINIC, ClinicRole.OWNER, VerificationStatus.APPROVED, false, false))
                .isFalse();
    }
}
