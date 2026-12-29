package in.medmate.pharmacy.application.teamchat;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.teamchat.TeamChatRules;
import in.medmate.pharmacy.domain.teamchat.TeamChatThread;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.StaffSubtypeRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatMemberRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatMessageRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatReceiptRepository;
import in.medmate.pharmacy.persistence.teamchat.TeamChatThreadRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

class TeamChatServiceTest {

  @Test
  void refusesAFileThatCannotBeRead() throws Exception {
    TeamChatThreadRepository threads = mock(TeamChatThreadRepository.class);
    TeamChatMemberRepository members = mock(TeamChatMemberRepository.class);
    TeamChatThread team = mock(TeamChatThread.class);
    when(team.getId()).thenReturn(TeamChatRules.TEAM_ID);
    when(team.getKind()).thenReturn("team");
    when(threads.findById(TeamChatRules.TEAM_ID)).thenReturn(Optional.of(team));
    when(members.findByThreadIdAndAccountId(any(), any())).thenReturn(Optional.empty());
    when(members.save(any())).thenAnswer(call -> call.getArgument(0));
    AppClock clock = mock(AppClock.class);
    when(clock.instant()).thenReturn(Instant.parse("2026-12-29T00:00:00Z"));
    TeamChatService chat =
        new TeamChatService(
            threads,
            members,
            mock(TeamChatMessageRepository.class),
            mock(TeamChatReceiptRepository.class),
            mock(AccountRepository.class),
            mock(StaffSubtypeRepository.class),
            clock,
            mock(in.medmate.pharmacy.application.audit.StaffAudit.class),
            mock(TeamChatEvents.class));
    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getBytes()).thenThrow(new IOException("bad"));
    Principal admin =
        new Principal(
            UUID.randomUUID(), AccountKind.ADMIN, null, false, false, null, List.of(), List.of());
    assertThatThrownBy(() -> chat.send(admin, TeamChatRules.TEAM_ID, "hi", file))
        .isInstanceOf(ApiException.class)
        .hasMessage(TeamChatRules.FILE_NAME);
  }

  @Test
  void refusesAPharmacyAccount() {
    TeamChatService chat =
        new TeamChatService(
            mock(TeamChatThreadRepository.class),
            mock(TeamChatMemberRepository.class),
            mock(TeamChatMessageRepository.class),
            mock(TeamChatReceiptRepository.class),
            mock(AccountRepository.class),
            mock(StaffSubtypeRepository.class),
            mock(AppClock.class),
            mock(in.medmate.pharmacy.application.audit.StaffAudit.class),
            mock(TeamChatEvents.class));
    Principal pharmacy =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_OWNER,
            UUID.randomUUID(),
            false,
            false,
            null,
            List.of(),
            List.of());
    assertThatThrownBy(() -> chat.people(pharmacy))
        .isInstanceOf(ApiException.class)
        .hasMessage(TeamChatRules.FORBIDDEN);
  }
}
