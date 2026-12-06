package in.medmate.pharmacy_server.support.access;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.StaffSubtype;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SupportAccessTest {

    private final UUID pharmacyId = UUID.fromString("00000000-0000-4000-8000-000000000301");
    private final UUID otherPharmacy = UUID.fromString("00000000-0000-4000-8000-000000000302");

    @Test
    void anApprovedOwnerUsesTheirOwnCasesAndCannotEditFaqs() {
        AccountPrincipal owner = principal(
                AccountType.PHARMACY, false, PharmacyRole.OWNER, VerificationStatus.APPROVED, pharmacyId, Set.of());

        assertThat(SupportAccess.faqs(owner)).isTrue();
        assertThat(SupportAccess.editFaqs(owner)).isFalse();
        assertThat(SupportAccess.createCase(owner)).isTrue();
        assertThat(SupportAccess.readCase(owner, pharmacyId, owner.id())).isTrue();
        assertThat(SupportAccess.readCase(owner, otherPharmacy, owner.id())).isFalse();
        assertThat(SupportAccess.readCase(owner, null, owner.id())).isFalse();
        assertThat(SupportAccess.reply(owner, pharmacyId, owner.id())).isTrue();
        assertThat(SupportAccess.claim(owner)).isFalse();
        assertThat(SupportAccess.resolve(owner, pharmacyId, owner.id())).isTrue();
        assertThat(SupportAccess.connect(owner)).isTrue();
    }

    @Test
    void pharmacyStaffAndAnUnapprovedOwnerCannotUseSupport() {
        AccountPrincipal staff = principal(
                AccountType.PHARMACY, false, PharmacyRole.STAFF, VerificationStatus.APPROVED, pharmacyId, Set.of());
        AccountPrincipal pending = principal(
                AccountType.PHARMACY,
                false,
                PharmacyRole.OWNER,
                VerificationStatus.PENDING_ADMIN,
                pharmacyId,
                Set.of());

        assertThat(SupportAccess.faqs(staff)).isFalse();
        assertThat(SupportAccess.createCase(staff)).isFalse();
        assertThat(SupportAccess.connect(staff)).isFalse();
        assertThat(SupportAccess.createCase(pending)).isFalse();
        assertThat(SupportAccess.faqs(pending)).isFalse();
    }

    @Test
    void adminReadsAndEditsFaqsButCannotClaimReplyOrResolve() {
        AccountPrincipal admin = principal(AccountType.ADMIN, false, null, null, null, Set.of());
        AccountPrincipal disabled = principal(AccountType.ADMIN, true, null, null, null, Set.of());

        assertThat(SupportAccess.editFaqs(admin)).isTrue();
        assertThat(SupportAccess.readCase(admin, pharmacyId, null)).isTrue();
        assertThat(SupportAccess.claim(admin)).isFalse();
        assertThat(SupportAccess.reply(admin, pharmacyId, null)).isFalse();
        assertThat(SupportAccess.resolve(admin, pharmacyId, null)).isFalse();
        assertThat(SupportAccess.createCase(admin)).isFalse();
        assertThat(SupportAccess.faqs(disabled)).isFalse();
    }

    @Test
    void supportCanClaimAndReplyAndOtherStaffCannot() {
        AccountPrincipal support = principal(AccountType.STAFF, false, null, null, null, Set.of(StaffSubtype.SUPPORT));
        AccountPrincipal finance = principal(AccountType.STAFF, false, null, null, null, Set.of(StaffSubtype.FINANCE));

        assertThat(SupportAccess.editFaqs(support)).isTrue();
        assertThat(SupportAccess.claim(support)).isTrue();
        assertThat(SupportAccess.reply(support, pharmacyId, null)).isTrue();
        assertThat(SupportAccess.reply(support, null, UUID.randomUUID())).isTrue();
        assertThat(SupportAccess.resolve(support, otherPharmacy, null)).isTrue();
        assertThat(SupportAccess.createCase(support)).isFalse();
        assertThat(SupportAccess.faqs(finance)).isFalse();
        assertThat(SupportAccess.claim(finance)).isFalse();
        assertThat(SupportAccess.connect(finance)).isFalse();
    }

    @Test
    void aCustomerOrRiderOpensOnlyTheirOwnCase() {
        UUID customerId = UUID.fromString("00000000-0000-4000-8000-000000000311");
        UUID riderId = UUID.fromString("00000000-0000-4000-8000-000000000312");
        AccountPrincipal customer = person(customerId, AccountType.CUSTOMER, false);
        AccountPrincipal rider = person(riderId, AccountType.RIDER, false);
        AccountPrincipal disabled = person(UUID.randomUUID(), AccountType.CUSTOMER, true);

        assertThat(SupportAccess.createCase(customer)).isTrue();
        assertThat(SupportAccess.createCase(rider)).isTrue();
        assertThat(SupportAccess.createCase(disabled)).isFalse();
        assertThat(SupportAccess.listCases(customer)).isTrue();
        assertThat(SupportAccess.connect(rider)).isTrue();
        assertThat(SupportAccess.readCase(customer, null, customerId)).isTrue();
        assertThat(SupportAccess.readCase(customer, null, riderId)).isFalse();
        assertThat(SupportAccess.readCase(customer, pharmacyId, customerId)).isFalse();
        assertThat(SupportAccess.reply(rider, null, riderId)).isTrue();
        assertThat(SupportAccess.reply(rider, null, customerId)).isFalse();
        assertThat(SupportAccess.resolve(customer, null, customerId)).isTrue();
        assertThat(SupportAccess.claim(customer)).isFalse();
        assertThat(SupportAccess.faqs(customer)).isFalse();
        assertThat(SupportAccess.faqs(rider)).isFalse();
    }

    private static AccountPrincipal person(UUID id, AccountType type, boolean disabled) {
        return new AccountPrincipal(
                id,
                "919800000001",
                type,
                "Ada",
                disabled,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(),
                true,
                null);
    }

    private static AccountPrincipal principal(
            AccountType type,
            boolean disabled,
            PharmacyRole role,
            VerificationStatus status,
            UUID pharmacyId,
            Set<StaffSubtype> subtypes) {
        return new AccountPrincipal(
                UUID.randomUUID(),
                "919800000000",
                type,
                "Ada",
                disabled,
                pharmacyId,
                role,
                status,
                null,
                null,
                subtypes,
                Set.of(),
                true,
                null);
    }
}
