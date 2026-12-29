import { request } from "@/services/api";
import type { TeamChatHit, TeamChatMessage, TeamChatPerson, TeamChatThread } from "./teamChatTypes";

export const teamChatService = {
  people() {
    return request<TeamChatPerson[]>("/api/v1/team-chat/people");
  },
  threads() {
    return request<TeamChatThread[]>("/api/v1/team-chat/threads");
  },
  direct(accountId: string) {
    return request<TeamChatThread>("/api/v1/team-chat/direct", {
      method: "POST",
      body: { accountId },
    });
  },
  group(name: string, memberIds: string[]) {
    return request<TeamChatThread>("/api/v1/team-chat/groups", {
      method: "POST",
      body: { name, memberIds },
    });
  },
  addMember(threadId: string, accountId: string) {
    return request<TeamChatThread>(`/api/v1/team-chat/groups/${threadId}/members`, {
      method: "POST",
      body: { accountId },
    });
  },
  removeMember(threadId: string, accountId: string) {
    return request<boolean>(`/api/v1/team-chat/groups/${threadId}/members/${accountId}`, {
      method: "DELETE",
    });
  },
  messages(threadId: string) {
    return request<TeamChatMessage[]>(`/api/v1/team-chat/threads/${threadId}/messages`);
  },
  send(threadId: string, text: string, file?: File | null) {
    const body = new FormData();
    body.set("text", text);
    if (file) body.set("file", file);
    return request<TeamChatMessage>(`/api/v1/team-chat/threads/${threadId}/messages`, {
      method: "POST",
      body,
    });
  },
  file(messageId: string) {
    return request<Blob>(`/api/v1/team-chat/messages/${messageId}/file`, { responseType: "blob" });
  },
  edit(messageId: string, body: string) {
    return request<TeamChatMessage>(`/api/v1/team-chat/messages/${messageId}`, {
      method: "PATCH",
      body: { body },
    });
  },
  remove(messageId: string) {
    return request<TeamChatMessage>(`/api/v1/team-chat/messages/${messageId}`, {
      method: "DELETE",
    });
  },
  read(threadId: string) {
    return request<boolean>(`/api/v1/team-chat/threads/${threadId}/read`, { method: "POST" });
  },
  search(q: string) {
    return request<TeamChatHit[]>("/api/v1/team-chat/search", { params: { q } });
  },
};
