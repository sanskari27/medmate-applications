package in.medmate.pharmacy_server.support.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy_server.identity.access.AccountType;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SupportRulesTest {

    private final UUID assignee = UUID.fromString("00000000-0000-4000-8000-000000000201");

    @Test
    void ticketKeepsTheCategoryAndTheFirstMessage() {
        SupportRules.Opened opened =
                SupportRules.open(AccountType.PHARMACY, "ticket", "  GST rate  ", "Billing", "  One line is wrong.  ");

        assertThat(opened.subject()).isEqualTo("GST rate");
        assertThat(opened.category()).isEqualTo("Billing");
        assertThat(opened.firstMessage()).isEqualTo("One line is wrong.");
    }

    @Test
    void blankTicketDetailsDoNotCreateAMessageAndChatIgnoresTheCategory() {
        SupportRules.Opened ticket = SupportRules.open(AccountType.PHARMACY, "ticket", "Stock", "Inventory", "  ");
        SupportRules.Opened chat =
                SupportRules.open(AccountType.PHARMACY, "chat", "Need a person", "Billing", "ignore me");

        assertThat(ticket.firstMessage()).isNull();
        assertThat(chat.category()).isEqualTo("Live chat");
        assertThat(chat.firstMessage()).isNull();
    }

    @Test
    void unknownCategoryAndBlankSubjectAreRejected() {
        assertThatThrownBy(() -> SupportRules.open(AccountType.PHARMACY, "ticket", "GST", "Shipping", null))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Category is not recognised.");
        assertThatThrownBy(() -> SupportRules.open(AccountType.CUSTOMER, "ticket", "Late", "Inventory", null))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Category is not recognised.");
        assertThatThrownBy(() -> SupportRules.open(AccountType.PHARMACY, "chat", "  ", null, null))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Subject is required.");
        assertThatThrownBy(() -> SupportRules.open(AccountType.RIDER, "note", "Pay", "Payout", null))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Support case kind is not recognised.");

        SupportRules.Opened order = SupportRules.open(AccountType.CUSTOMER, "ticket", "Late order", "Orders", null);
        SupportRules.Opened safety = SupportRules.open(AccountType.RIDER, "ticket", "Route", "Safety", "Dark lane");
        assertThat(order.category()).isEqualTo("Orders");
        assertThat(order.firstMessage()).isNull();
        assertThat(safety.firstMessage()).isEqualTo("Dark lane");
        assertThat(SupportRules.ticketCategories(null)).isEqualTo(SupportRules.TICKET_CATEGORIES);
    }

    @Test
    void claimOpensTheCaseAndASecondClaimConflicts() {
        SupportRules.Phase waiting = new SupportRules.Phase(SupportRules.Status.WAITING, null);
        SupportRules.Phase open = SupportRules.claim(waiting, assignee);

        assertThat(open.status()).isEqualTo(SupportRules.Status.OPEN);
        assertThat(open.assigneeId()).isEqualTo(assignee);
        assertThatThrownBy(() -> SupportRules.claim(open, UUID.randomUUID()))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("This chat has already been picked up.");
    }

    @Test
    void replyLeavesTheAssigneeUnchangedUntilResolve() {
        SupportRules.Phase waiting = new SupportRules.Phase(SupportRules.Status.WAITING, null);
        SupportRules.Phase open = SupportRules.claim(waiting, assignee);

        assertThat(SupportRules.reply(waiting)).isEqualTo(waiting);
        assertThat(SupportRules.reply(open)).isEqualTo(open);

        SupportRules.Phase resolved = SupportRules.resolve(open);
        assertThat(resolved.status()).isEqualTo(SupportRules.Status.RESOLVED);
        assertThat(resolved.assigneeId()).isEqualTo(assignee);
        assertThatThrownBy(() -> SupportRules.reply(resolved))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("This chat is already resolved.");
        assertThatThrownBy(() -> SupportRules.resolve(resolved))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("This chat is already resolved.");
    }

    @Test
    void aPhotoCanStandAloneAndACaptionStillHasToFit() {
        assertThat(SupportRules.caption("  Thanks  ", false)).isEqualTo("Thanks");
        assertThat(SupportRules.caption("  ", true)).isEmpty();
        assertThat(SupportRules.caption(null, true)).isEmpty();
        assertThatThrownBy(() -> SupportRules.caption("  ", false))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Message is required.");
        assertThatThrownBy(() -> SupportRules.caption("x".repeat(4001), true))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Message is too long.");

        byte[] jpeg = new byte[] {1, 2, 3};
        SupportRules.Photo photo = SupportRules.photo("image/jpg; charset=binary", jpeg);
        assertThat(photo.type()).isEqualTo("image/jpeg");
        assertThat(SupportRules.photo("image/png", jpeg).type()).isEqualTo("image/png");
        assertThat(SupportRules.photo("image/webp", jpeg).type()).isEqualTo("image/webp");
        assertThat(SupportRules.photo("image/jpeg", null)).isNull();
        assertThatThrownBy(() -> SupportRules.photo(null, jpeg))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Photo must be a JPEG, PNG, or WebP.");
        assertThat(SupportRules.photo(null, new byte[0])).isNull();
        assertThatThrownBy(() -> SupportRules.photo("image/gif", jpeg))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Photo must be a JPEG, PNG, or WebP.");
        assertThatThrownBy(() -> SupportRules.photo("image/jpeg", new byte[SupportRules.IMAGE_LIMIT + 1]))
                .isInstanceOf(SupportProblem.class)
                .hasMessage("Photo is too large.");

        assertThat(SupportRules.dataUrl("image/jpeg", jpeg)).startsWith("data:image/jpeg;base64,");
        assertThat(SupportRules.dataUrl("  ", jpeg)).isNull();
        assertThat(SupportRules.dataUrl(null, jpeg)).isNull();
        assertThat(SupportRules.dataUrl("image/jpeg", new byte[0])).isNull();
        assertThat(SupportRules.dataUrl("image/jpeg", null)).isNull();
    }
}
