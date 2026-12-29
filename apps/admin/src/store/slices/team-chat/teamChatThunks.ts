import { teamChatService } from "@/services/team-chat";
import { loadThunk } from "@/store/loadThunk";

const failed = "Could not load Team Chat";

export const fetchChatPeople = loadThunk(
  "teamChat/people",
  (_: void) => teamChatService.people(),
  failed,
);
export const fetchChatThreads = loadThunk(
  "teamChat/threads",
  (_: void) => teamChatService.threads(),
  failed,
);
export const fetchChatMessages = loadThunk(
  "teamChat/messages",
  (threadId: string) => teamChatService.messages(threadId),
  "Could not load this chat",
);
export const fetchChatSearch = loadThunk(
  "teamChat/search",
  (q: string) => teamChatService.search(q),
  "Could not search Team Chat",
);
