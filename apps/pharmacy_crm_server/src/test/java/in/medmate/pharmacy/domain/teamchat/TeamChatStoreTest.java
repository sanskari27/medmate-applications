package in.medmate.pharmacy.domain.teamchat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TeamChatStoreTest {

  private static final Instant NOW = Instant.parse("2026-12-29T00:00:00Z");

  @Test
  void storesAThreadAMemberAMessageAndAReceipt() throws Exception {
    UUID ada = UUID.randomUUID();
    UUID nia = UUID.randomUUID();
    TeamChatThread direct = TeamChatThread.direct(ada, nia, ada, NOW);
    assertThat(direct.getId()).isNotNull();
    assertThat(direct.getKind()).isEqualTo("direct");
    assertThat(direct.getName()).isNull();
    assertThat(direct.getDirectLow()).isEqualTo(ada);
    assertThat(direct.getDirectHigh()).isEqualTo(nia);
    assertThat(direct.getLastMessageAt()).isNull();
    direct.touch(NOW);
    assertThat(direct.getLastMessageAt()).isEqualTo(NOW);

    TeamChatThread group = TeamChatThread.group("Night", ada, NOW);
    assertThat(group.getKind()).isEqualTo("group");
    assertThat(group.getName()).isEqualTo("Night");

    TeamChatMember member = TeamChatMember.join(group.getId(), ada, NOW);
    assertThat(member.getThreadId()).isEqualTo(group.getId());
    assertThat(member.getAccountId()).isEqualTo(ada);
    assertThat(member.getLastReadAt()).isNull();
    member.read(NOW);
    assertThat(member.getLastReadAt()).isEqualTo(NOW);

    TeamChatMessage message =
        TeamChatMessage.create(
            group.getId(), ada, "hi", NOW, "a.txt", "text/plain", "x".getBytes());
    assertThat(message.getId()).isNotNull();
    assertThat(message.getThreadId()).isEqualTo(group.getId());
    assertThat(message.getAuthorId()).isEqualTo(ada);
    assertThat(message.getBody()).isEqualTo("hi");
    assertThat(message.getCreatedAt()).isEqualTo(NOW);
    assertThat(message.getEditedAt()).isNull();
    assertThat(message.getDeletedAt()).isNull();
    assertThat(message.getFileName()).isEqualTo("a.txt");
    assertThat(message.getFileType()).isEqualTo("text/plain");
    assertThat(message.getFileBytes()).isEqualTo("x".getBytes());
    assertThat(message.deleted()).isFalse();
    message.edit("hello", NOW);
    assertThat(message.getBody()).isEqualTo("hello");
    assertThat(message.getEditedAt()).isEqualTo(NOW);
    message.delete(NOW);
    assertThat(message.deleted()).isTrue();
    assertThat(message.getDeletedAt()).isEqualTo(NOW);
    assertThat(message.getBody()).isEmpty();
    assertThat(message.getFileName()).isNull();
    assertThat(message.getFileType()).isNull();
    assertThat(message.getFileBytes()).isNull();

    TeamChatReceipt receipt = TeamChatReceipt.of(message.getId(), nia, NOW);
    assertThat(receipt.getMessageId()).isEqualTo(message.getId());
    assertThat(receipt.getAccountId()).isEqualTo(nia);
    assertThat(receipt.getReadAt()).isEqualTo(NOW);

    for (Class<?> type :
        new Class<?>[] {
          TeamChatThread.class, TeamChatMember.class, TeamChatMessage.class, TeamChatReceipt.class
        }) {
      var constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      assertThat(constructor.newInstance()).isNotNull();
    }
  }
}
