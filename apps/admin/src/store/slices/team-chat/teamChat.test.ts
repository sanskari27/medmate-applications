import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { teamChatService } from "@/services/team-chat";
import {
  selectChatHits,
  selectChatMessages,
  selectChatPeople,
  selectChatThreads,
  selectChatTick,
  selectChatUnread,
} from "./teamChatSelectors";
import { chatTick, clearChatHits, teamChatReducer } from "./teamChatSlice";
import {
  fetchChatMessages,
  fetchChatPeople,
  fetchChatSearch,
  fetchChatThreads,
} from "./teamChatThunks";

vi.mock("@/services/team-chat", () => ({
  teamChatService: {
    people: vi.fn(),
    threads: vi.fn(),
    messages: vi.fn(),
    search: vi.fn(),
  },
}));

describe("team chat slice", () => {
  it("stores threads and counts unread messages", async () => {
    vi.mocked(teamChatService.threads).mockResolvedValue([
      {
        id: "t",
        kind: "team",
        name: "Team",
        unread: 2,
        preview: "",
        lastMessageAt: null,
        members: [],
      },
    ]);
    const store = configureStore({ reducer: { teamChat: teamChatReducer } });
    await store.dispatch(fetchChatThreads());
    expect(selectChatUnread(store.getState())).toBe(2);
    store.dispatch(chatTick());
    expect(store.getState().teamChat.tick).toBe(1);
  });

  it("stores a load error and clears search hits", async () => {
    vi.mocked(teamChatService.people).mockRejectedValue({ detail: "No" });
    vi.mocked(teamChatService.messages).mockResolvedValue([]);
    vi.mocked(teamChatService.search).mockResolvedValue([]);
    const store = configureStore({ reducer: { teamChat: teamChatReducer } });
    await store.dispatch(fetchChatPeople());
    expect(store.getState().teamChat.people.status).toBe("failed");
    await store.dispatch(fetchChatMessages("t"));
    await store.dispatch(fetchChatSearch("hi"));
    store.dispatch(clearChatHits());
    expect(store.getState().teamChat.hits.data).toBeNull();
    expect(selectChatPeople(store.getState()).status).toBe("failed");
    expect(selectChatThreads(store.getState()).data).toBeNull();
    expect(selectChatMessages(store.getState()).data).toEqual([]);
    expect(selectChatHits(store.getState()).data).toBeNull();
    expect(selectChatTick(store.getState())).toBe(0);
    expect(
      selectChatUnread({
        teamChat: {
          ...store.getState().teamChat,
          threads: { data: null, status: "idle", error: null },
        },
      }),
    ).toBe(0);
  });
});
