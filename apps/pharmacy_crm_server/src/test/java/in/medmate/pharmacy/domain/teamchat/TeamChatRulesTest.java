package in.medmate.pharmacy.domain.teamchat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TeamChatRulesTest {

  @Test
  void staffMayUseChatAndPharmacyMayNot() {
    TeamChatRules.requireUse(staff());
    assertThatThrownBy(() -> TeamChatRules.requireUse(pharmacy()))
        .isInstanceOf(TeamChatRules.Invalid.class)
        .hasMessage(TeamChatRules.FORBIDDEN);
    assertThatThrownBy(() -> TeamChatRules.requireUse(null)).hasMessage(TeamChatRules.FORBIDDEN);
    assertThatThrownBy(
            () ->
                TeamChatRules.requireUse(
                    new Principal(
                        UUID.randomUUID(),
                        AccountKind.PLATFORM_STAFF,
                        null,
                        false,
                        false,
                        null,
                        List.of(),
                        List.of())))
        .hasMessage(TeamChatRules.FORBIDDEN);
    TeamChatRules.Invalid refused = new TeamChatRules.Invalid(TeamChatRules.FORBIDDEN, true);
    assertThat(refused.forbidden()).isTrue();
    assertThat(new TeamChatRules.Invalid(TeamChatRules.EMPTY).forbidden()).isFalse();
  }

  @Test
  void aMessageNeedsTextOrAFileAndStaysWithinTheLimits() {
    assertThat(TeamChatRules.body("  hello  ", false)).isEqualTo("hello");
    assertThat(TeamChatRules.body(" ", true)).isEmpty();
    assertThatThrownBy(() -> TeamChatRules.body(" ", false)).hasMessage(TeamChatRules.EMPTY);
    assertThatThrownBy(() -> TeamChatRules.body(null, false)).hasMessage(TeamChatRules.EMPTY);
    assertThatThrownBy(() -> TeamChatRules.body("x".repeat(4001), false))
        .hasMessage(TeamChatRules.BODY_LONG);
  }

  @Test
  void aFileNameDropsThePathAndAFileHasASize() {
    assertThat(TeamChatRules.fileName("C:\\\\tmp\\\\payouts.pdf")).isEqualTo("payouts.pdf");
    assertThatThrownBy(() -> TeamChatRules.fileName(null)).hasMessage(TeamChatRules.FILE_NAME);
    assertThatThrownBy(() -> TeamChatRules.fileName("..")).hasMessage(TeamChatRules.FILE_NAME);
    assertThatThrownBy(() -> TeamChatRules.fileName(" ")).hasMessage(TeamChatRules.FILE_NAME);
    assertThatThrownBy(() -> TeamChatRules.fileName(".")).hasMessage(TeamChatRules.FILE_NAME);
    assertThatThrownBy(() -> TeamChatRules.fileName("x".repeat(201)))
        .hasMessage(TeamChatRules.FILE_NAME);
    assertThat(TeamChatRules.fileName("folder/payouts.pdf")).isEqualTo("payouts.pdf");
    assertThatThrownBy(() -> TeamChatRules.fileName("folder/")).hasMessage(TeamChatRules.FILE_NAME);
    TeamChatRules.fileSize(1);
    assertThatThrownBy(() -> TeamChatRules.fileSize(0)).hasMessage(TeamChatRules.FILE_EMPTY);
    assertThatThrownBy(() -> TeamChatRules.fileSize(TeamChatRules.FILE_MAX + 1))
        .hasMessage(TeamChatRules.FILE_LARGE);
  }

  @Test
  void onlyTheSenderChangesALiveMessage() {
    UUID ada = UUID.randomUUID();
    UUID nia = UUID.randomUUID();
    TeamChatRules.sender(ada, ada, false);
    assertThatThrownBy(() -> TeamChatRules.sender(ada, nia, false))
        .hasMessage(TeamChatRules.NOT_SENDER);
    assertThatThrownBy(() -> TeamChatRules.sender(ada, ada, true))
        .hasMessage(TeamChatRules.DELETED);
    assertThatThrownBy(() -> TeamChatRules.notSelf(ada, ada)).hasMessage(TeamChatRules.SELF);
  }

  @Test
  void groupNameSearchAndDirectPairAreChecked() {
    assertThat(TeamChatRules.groupName(" Night ")).isEqualTo("Night");
    assertThatThrownBy(() -> TeamChatRules.groupName(null)).hasMessage(TeamChatRules.GROUP_NAME);
    assertThatThrownBy(() -> TeamChatRules.groupName(" ")).hasMessage(TeamChatRules.GROUP_NAME);
    assertThatThrownBy(() -> TeamChatRules.groupName("x".repeat(81)))
        .hasMessage(TeamChatRules.GROUP_NAME);
    assertThat(TeamChatRules.search(" payout ")).isEqualTo("payout");
    assertThatThrownBy(() -> TeamChatRules.search(null)).hasMessage(TeamChatRules.SEARCH);
    assertThatThrownBy(() -> TeamChatRules.search("")).hasMessage(TeamChatRules.SEARCH);
    assertThatThrownBy(() -> TeamChatRules.search("x".repeat(81))).hasMessage(TeamChatRules.SEARCH);
    TeamChatRules.notSelf(UUID.randomUUID(), UUID.randomUUID());
    UUID low = UUID.fromString("00000000-0000-4000-8000-000000000001");
    UUID high = UUID.fromString("00000000-0000-4000-8000-000000000002");
    assertThat(TeamChatRules.pair(high, low)).containsExactly(low, high);
    assertThat(TeamChatRules.pair(low, high)).containsExactly(low, high);
  }

  private static Principal staff() {
    return new Principal(
        UUID.randomUUID(),
        AccountKind.PLATFORM_STAFF,
        null,
        false,
        false,
        null,
        List.of(),
        List.of("finance"));
  }

  private static Principal pharmacy() {
    return new Principal(UUID.randomUUID(), AccountKind.PHARMACY_OWNER, UUID.randomUUID());
  }
}
