import type { TeamChatState } from "./teamChatTypes";

type Tree = { teamChat: TeamChatState };

export const selectChatPeople = (state: Tree) => state.teamChat.people;
export const selectChatThreads = (state: Tree) => state.teamChat.threads;
export const selectChatMessages = (state: Tree) => state.teamChat.messages;
export const selectChatHits = (state: Tree) => state.teamChat.hits;
export const selectChatTick = (state: Tree) => state.teamChat.tick;
export const selectChatUnread = (state: Tree) => {
  const rows = state.teamChat.threads.data;
  if (!Array.isArray(rows)) return 0;
  return rows.reduce((sum, thread) => sum + thread.unread, 0);
};
