package in.medmate.pharmacy.feature.teamchat;

import in.medmate.pharmacy.application.teamchat.TeamChatService;
import in.medmate.pharmacy.application.teamchat.TeamChatService.FileDownload;
import in.medmate.pharmacy.application.teamchat.TeamChatService.MessageView;
import in.medmate.pharmacy.application.teamchat.TeamChatService.PersonView;
import in.medmate.pharmacy.application.teamchat.TeamChatService.SearchHit;
import in.medmate.pharmacy.application.teamchat.TeamChatService.ThreadView;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class TeamChatController {

  private final TeamChatService chat;

  public TeamChatController(TeamChatService chat) {
    this.chat = chat;
  }

  @GetMapping("/api/v1/team-chat/people")
  public ResponseEntity<ApiResponse<List<PersonView>>> people() {
    return ResponseEntity.ok(ApiResponse.ok(chat.people(CurrentPrincipal.require())));
  }

  @GetMapping("/api/v1/team-chat/threads")
  public ResponseEntity<ApiResponse<List<ThreadView>>> threads() {
    return ResponseEntity.ok(ApiResponse.ok(chat.threads(CurrentPrincipal.require())));
  }

  @PostMapping("/api/v1/team-chat/direct")
  public ResponseEntity<ApiResponse<ThreadView>> direct(@RequestBody Map<String, Object> body) {
    return ResponseEntity.ok(
        ApiResponse.ok(chat.direct(CurrentPrincipal.require(), id(body.get("accountId")))));
  }

  @PostMapping("/api/v1/team-chat/groups")
  public ResponseEntity<ApiResponse<ThreadView>> group(@RequestBody Map<String, Object> body) {
    @SuppressWarnings("unchecked")
    List<Object> raw = (List<Object>) body.get("memberIds");
    List<UUID> members = raw == null ? null : raw.stream().map(TeamChatController::id).toList();
    Object name = body.get("name");
    return ResponseEntity.ok(
        ApiResponse.ok(
            chat.group(
                CurrentPrincipal.require(), name == null ? null : name.toString(), members)));
  }

  @PostMapping("/api/v1/team-chat/groups/{id}/members")
  public ResponseEntity<ApiResponse<ThreadView>> addMember(
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return ResponseEntity.ok(
        ApiResponse.ok(chat.addMember(CurrentPrincipal.require(), id, id(body.get("accountId")))));
  }

  @DeleteMapping("/api/v1/team-chat/groups/{id}/members/{accountId}")
  public ResponseEntity<ApiResponse<Boolean>> removeMember(
      @PathVariable UUID id, @PathVariable UUID accountId) {
    chat.removeMember(CurrentPrincipal.require(), id, accountId);
    return ResponseEntity.ok(ApiResponse.ok(Boolean.TRUE));
  }

  @GetMapping("/api/v1/team-chat/threads/{id}/messages")
  public ResponseEntity<ApiResponse<List<MessageView>>> messages(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(chat.messages(CurrentPrincipal.require(), id)));
  }

  @PostMapping(
      value = "/api/v1/team-chat/threads/{id}/messages",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<MessageView>> send(
      @PathVariable UUID id,
      @RequestParam(value = "text", required = false) String text,
      @RequestParam(value = "file", required = false) MultipartFile file) {
    return ResponseEntity.ok(ApiResponse.ok(chat.send(CurrentPrincipal.require(), id, text, file)));
  }

  @GetMapping("/api/v1/team-chat/messages/{id}/file")
  public ResponseEntity<byte[]> file(@PathVariable UUID id) {
    FileDownload file = chat.file(CurrentPrincipal.require(), id);
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .body(file.body());
  }

  @PatchMapping("/api/v1/team-chat/messages/{id}")
  public ResponseEntity<ApiResponse<MessageView>> edit(
      @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
    Object text = body == null ? null : body.get("body");
    return ResponseEntity.ok(
        ApiResponse.ok(
            chat.edit(CurrentPrincipal.require(), id, text == null ? null : text.toString())));
  }

  @DeleteMapping("/api/v1/team-chat/messages/{id}")
  public ResponseEntity<ApiResponse<MessageView>> delete(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(chat.delete(CurrentPrincipal.require(), id)));
  }

  @PostMapping("/api/v1/team-chat/threads/{id}/read")
  public ResponseEntity<ApiResponse<Boolean>> read(@PathVariable UUID id) {
    chat.read(CurrentPrincipal.require(), id);
    return ResponseEntity.ok(ApiResponse.ok(Boolean.TRUE));
  }

  @GetMapping("/api/v1/team-chat/search")
  public ResponseEntity<ApiResponse<List<SearchHit>>> search(@RequestParam String q) {
    return ResponseEntity.ok(ApiResponse.ok(chat.search(CurrentPrincipal.require(), q)));
  }

  private static UUID id(Object raw) {
    try {
      return UUID.fromString(String.valueOf(raw));
    } catch (RuntimeException exception) {
      throw in.medmate.pharmacy.shared.exception.ApiException.badRequest(
          "That person cannot use Team Chat.");
    }
  }
}
