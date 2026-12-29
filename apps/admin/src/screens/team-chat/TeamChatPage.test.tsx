import {
  act,
  cleanup,
  createEvent,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { createAppStore } from "@/store";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { chatTick } from "@/store/slices/team-chat";
import { held, json, openPage } from "../../../test-page";
import { TeamChatPage } from "./TeamChatPage";

let calls: string[] = [];

const team = {
  id: "team",
  kind: "team" as const,
  name: "Team",
  unread: 1,
  preview: "Hi",
  lastMessageAt: "2026-12-29T10:00:00Z",
  members: [],
};
const group = {
  ...team,
  id: "group",
  kind: "group" as const,
  name: "Night shift",
  unread: 0,
  members: [
    { id: "account-id", displayName: "Ada", roleLabel: "Platform admin" },
    { id: "nia", displayName: "Nia", roleLabel: "Finance" },
  ],
};
const direct = { ...team, id: "direct", kind: "direct" as const, name: "Nia", unread: 0 };
const people = [
  { id: "account-id", displayName: "Ada", roleLabel: "Platform admin" },
  { id: "nia", displayName: "Nia", roleLabel: "Finance" },
  { id: "sam", displayName: "Sam", roleLabel: "Sales" },
];
const mine = {
  id: "m1",
  threadId: "team",
  authorId: "account-id",
  authorName: "Ada",
  body: "Need the payout file",
  createdAt: "2026-12-29T10:02:00Z",
  editedAt: "2026-12-29T10:03:00Z",
  deleted: false,
  fileName: "payouts.pdf",
  fileSize: 9,
  seenCount: 1,
  seenNames: ["Nia"],
};
const theirs = {
  ...mine,
  id: "m2",
  authorId: "nia",
  authorName: "Nia",
  body: "Sending now",
  editedAt: null,
  fileName: null,
  fileSize: null,
  seenCount: 0,
  seenNames: [],
};
const gone = { ...mine, id: "m3", deleted: true, body: "", fileName: null };
const unseen = { ...mine, id: "m4", seenCount: 0, seenNames: [], editedAt: null, fileName: null };

type Answer = Response | Promise<Response> | undefined;

function serveChat(extra?: (url: URL, request: Request) => Answer) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const request = input as Request;
      const url = new URL(request.url);
      calls.push(`${request.method} ${url.pathname}`);
      const custom = await extra?.(url, request);
      if (custom) return custom;
      if (url.pathname === "/api/v1/team-chat/people") return json(people);
      if (url.pathname === "/api/v1/team-chat/threads") return json([team, direct, group]);
      if (url.pathname.endsWith("/messages") && request.method === "GET") {
        if (url.pathname.includes("/direct/")) {
          return json([
            { ...mine, threadId: "direct", seenCount: 0, editedAt: null, fileName: null },
          ]);
        }
        if (url.pathname.includes("/group/")) {
          return json([unseen, { ...unseen, id: "m5", body: "", fileName: "only.txt" }]);
        }
        return json([mine, theirs, gone]);
      }
      if (url.pathname.endsWith("/messages") && request.method === "POST") return json(mine);
      if (url.pathname.endsWith("/read")) return json(true);
      if (url.pathname === "/api/v1/team-chat/search") {
        return json([
          {
            threadId: "direct",
            messageId: "m1",
            snippet: "payout",
            sender: "Ada",
            createdAt: mine.createdAt,
          },
        ]);
      }
      if (url.pathname === "/api/v1/team-chat/direct") return json(direct);
      if (url.pathname === "/api/v1/team-chat/groups") return json(group);
      if (url.pathname.includes("/members")) return json(group);
      if (url.pathname.endsWith("/file")) {
        return new Response(new Blob(["pdf"]), {
          headers: { "content-type": "application/octet-stream" },
        });
      }
      if (request.method === "PATCH" || request.method === "DELETE") return json(mine);
      return json({ detail: "Not found" }, 404);
    }),
  );
}

const width = window.innerWidth;

beforeEach(() => {
  calls = [];
  URL.createObjectURL = vi.fn(() => "blob:file");
  URL.revokeObjectURL = vi.fn();
  HTMLAnchorElement.prototype.click = vi.fn();
});

afterEach(() => {
  window.innerWidth = width;
  vi.restoreAllMocks();
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const open = () => openPage("/team-chat", { "/team-chat": <TeamChatPage /> });
const chat = (name: string) => screen.findByRole("region", { name: `Chat: ${name}` });
const chats = () => screen.getByRole("list", { name: "Chats" });
const pick = (name: RegExp) => fireEvent.click(within(chats()).getByRole("button", { name }));
const field = (name: string) => screen.getByRole("textbox", { name: `Message ${name}` });
const type = (name: string, value: string) => fireEvent.change(field(name), { target: { value } });
const press = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));
const sent = (path: string) => calls.filter((call) => call === path).length;
const enabled = (name: string | RegExp) =>
  waitFor(() => expect(screen.getByRole("button", { name })).toHaveProperty("disabled", false));

const TEAM = "/api/v1/team-chat/threads/team/messages";

describe("TeamChatPage", () => {
  it("opens the Team room at the first new message", async () => {
    serveChat();
    open();
    expect(await screen.findByText("Need the payout file")).toBeTruthy();
    expect(screen.getByText("Message deleted")).toBeTruthy();
    expect(screen.getByText("New messages").closest("li")!.textContent).toContain("Sending now");
    expect(within(chats()).getByRole("button", { name: /Team/ }).getAttribute("aria-current")).toBe(
      "true",
    );
    await waitFor(() => expect(sent("POST /api/v1/team-chat/threads/team/read")).toBe(1));
  });

  it("shows who read a message, and downloads its file", async () => {
    serveChat();
    open();
    fireEvent.click(await screen.findByRole("button", { name: "1 read" }));
    expect(screen.getByText("Read by Nia")).toBeTruthy();
    press("1 read");
    expect(screen.queryByText("Read by Nia")).toBeNull();
    press("Download payouts.pdf");
    await waitFor(() => expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:file"));
  });

  it("edits a message", async () => {
    serveChat();
    open();
    fireEvent.click(await screen.findByRole("button", { name: "Edit" }));
    press("Cancel");
    press("Edit");
    fireEvent.keyDown(screen.getByLabelText("Edit message"), { key: "Escape" });
    press("Edit");
    const edit = screen.getByLabelText("Edit message");
    fireEvent.change(edit, { target: { value: "" } });
    // The file of this message stays, so its text can go.
    expect(screen.getByRole("button", { name: "Save" })).toHaveProperty("disabled", false);
    fireEvent.change(edit, { target: { value: "Updated" } });
    fireEvent.keyDown(edit, { key: "a" });
    fireEvent.keyDown(edit, { key: "Enter", shiftKey: true });
    fireEvent.keyDown(edit, { key: "Enter", isComposing: true });
    expect(sent("PATCH /api/v1/team-chat/messages/m1")).toBe(0);
    fireEvent.keyDown(edit, { key: "Enter" });
    fireEvent.keyDown(edit, { key: "Enter" });
    await screen.findByRole("button", { name: "Edit" });
    expect(sent("PATCH /api/v1/team-chat/messages/m1")).toBe(1);
  });

  it("keeps the edited text when the server refuses it", async () => {
    serveChat((_, request) =>
      request.method === "PATCH" ? json({ detail: "Too late" }, 409) : undefined,
    );
    open();
    fireEvent.click(await screen.findByRole("button", { name: "Edit" }));
    press("Save");
    expect(await screen.findByText("Too late")).toBeTruthy();
    expect(screen.getByLabelText("Edit message")).toBeTruthy();
  });

  it("asks before it deletes a message", async () => {
    let refuse = true;
    serveChat((_, request) =>
      request.method === "DELETE" && refuse ? json({ detail: "Not now" }, 500) : undefined,
    );
    open();
    fireEvent.click(await screen.findByRole("button", { name: "Delete" }));
    fireEvent.click(await screen.findByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    press("Delete");
    fireEvent.click(await screen.findByRole("button", { name: "Delete message" }));
    expect(await within(screen.getByRole("dialog")).findByText("Not now")).toBeTruthy();
    refuse = false;
    press("Delete message");
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(sent("DELETE /api/v1/team-chat/messages/m1")).toBe(2);
  });

  it("sends with Enter and with the button, but never an empty message", async () => {
    serveChat();
    open();
    await screen.findByText("Need the payout file");
    fireEvent.keyDown(field("Team"), { key: "Enter" });
    fireEvent.submit(field("Team").closest("form")!);
    type("Team", "Hello");
    fireEvent.keyDown(field("Team"), { key: "a" });
    fireEvent.keyDown(field("Team"), { key: "Enter", shiftKey: true });
    fireEvent.keyDown(field("Team"), { key: "Enter", isComposing: true });
    expect(sent(`POST ${TEAM}`)).toBe(0);
    fireEvent.keyDown(field("Team"), { key: "Enter" });
    expect(field("Team")).toHaveProperty("value", "");
    type("Team", "Again");
    await enabled("Send");
    press("Send");
    await waitFor(() => expect(sent(`POST ${TEAM}`)).toBe(2));
  });

  it("gives back a message that was not sent, before what was typed since", async () => {
    const answer = held();
    serveChat((url, request) =>
      request.method === "POST" && url.pathname === TEAM ? answer.ask() : undefined,
    );
    open();
    await screen.findByText("Need the payout file");
    type("Team", "First");
    press("Send");
    type("Team", "Second");
    answer.send(json({ detail: "Busy" }, 503));
    expect(await screen.findByText("Busy")).toBeTruthy();
    expect(field("Team")).toHaveProperty("value", "First\nSecond");
  });

  it("counts the letters of a long message", async () => {
    serveChat();
    open();
    await screen.findByText("Need the payout file");
    type("Team", "a".repeat(3990));
    expect(screen.getByText("10 characters left")).toBeTruthy();
    type("Team", "a".repeat(4001));
    expect(screen.getByText("1 characters too long")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Send" })).toHaveProperty("disabled", true);
  });

  it("attaches a file by choice, by paste and by drop", async () => {
    serveChat();
    open();
    await screen.findByText("Need the payout file");
    const notes = new File(["x"], "notes.txt");
    const attach = screen.getByLabelText("Attach a file");
    fireEvent.change(attach, { target: { files: [] } });
    fireEvent.change(attach, { target: { files: [notes] } });
    expect(screen.getByText("notes.txt")).toBeTruthy();
    press("Remove file");
    expect(screen.queryByText("notes.txt")).toBeNull();

    const paste = (files: File[], text: string) =>
      fireEvent.paste(field("Team"), { clipboardData: { files, getData: () => text } });
    paste([], "words");
    paste([notes], "a table");
    expect(screen.queryByText("notes.txt")).toBeNull();
    paste([notes], "");
    expect(screen.getByText("notes.txt")).toBeTruthy();
    press("Remove file");

    const room = await chat("Team");
    const leave = (to: Element) => {
      // jsdom has no DragEvent, so the test sets where the pointer goes.
      const event = createEvent.dragLeave(room);
      Object.defineProperty(event, "relatedTarget", { value: to });
      fireEvent(room, event);
    };
    fireEvent.dragOver(room, { dataTransfer: { types: ["text/plain"], files: [] } });
    fireEvent.drop(room, { dataTransfer: { types: ["text/plain"], files: [] } });
    expect(screen.queryByText("Drop the file to attach it")).toBeNull();
    fireEvent.dragOver(room, { dataTransfer: { types: ["Files"], files: [] } });
    leave(field("Team"));
    expect(screen.getByText("Drop the file to attach it")).toBeTruthy();
    leave(document.body);
    expect(screen.queryByText("Drop the file to attach it")).toBeNull();
    const large = new File(["x"], "large.zip");
    Object.defineProperty(large, "size", { value: 11 * 1024 * 1024 });
    fireEvent.drop(room, { dataTransfer: { types: ["Files"], files: [large] } });
    expect(screen.getByText("A file can be at most 10 MB.")).toBeTruthy();
    fireEvent.drop(room, { dataTransfer: { types: ["Files"], files: [new File([], "none")] } });
    expect(screen.getByText("That file is empty.")).toBeTruthy();
    fireEvent.drop(room, { dataTransfer: { types: ["Files"], files: [notes] } });
    press("Send");
    await waitFor(() => expect(screen.queryByText("notes.txt")).toBeNull());
    expect(sent(`POST ${TEAM}`)).toBe(1);
  });

  it("keeps a draft with its own chat", async () => {
    serveChat();
    open();
    await screen.findByText("Need the payout file");
    type("Team", "Only for the team");
    pick(/^Nia/);
    await chat("Nia");
    expect(field("Nia")).toHaveProperty("value", "");
    expect(document.activeElement).toBe(field("Nia"));
    expect(within(chats()).getByText("Draft:")).toBeTruthy();
    pick(/^Team/);
    expect(field("Team")).toHaveProperty("value", "Only for the team");
  });

  it("searches chats and messages, and opens a result", async () => {
    let lost = false;
    serveChat((url) => {
      if (url.pathname !== "/api/v1/team-chat/search") return undefined;
      if (url.searchParams.get("q") === "zebra") return json([]);
      if (url.searchParams.get("q") === "down") return json({ detail: "No search" }, 500);
      const hit = {
        threadId: "direct",
        snippet: lost ? "the payout is gone" : "the payout",
        sender: "Ada",
      };
      return json([{ ...hit, messageId: lost ? "gone" : "m1", createdAt: mine.createdAt }]);
    });
    open();
    await screen.findByText("Need the payout file");
    const search = screen.getByRole("searchbox");
    fireEvent.change(search, { target: { value: "ni" } });
    expect(within(chats()).queryByRole("button", { name: /^Team/ })).toBeNull();
    fireEvent.change(search, { target: { value: "zebra" } });
    expect(await screen.findByText("No message has these words.")).toBeTruthy();
    fireEvent.change(search, { target: { value: "payout" } });
    fireEvent.submit(search);
    expect(sent("GET /api/v1/team-chat/search")).toBe(2);
    fireEvent.click(await screen.findByRole("button", { name: /Ada .*the payout/ }));
    expect(await screen.findByText("Sent")).toBeTruthy();
    expect(search).toHaveProperty("value", "payout");
    lost = true;
    fireEvent.change(search, { target: { value: "the pay" } });
    fireEvent.click(await screen.findByRole("button", { name: /Ada .*the payout is gone/ }));
    expect(await chat("Nia")).toBeTruthy();
    fireEvent.change(search, { target: { value: "down" } });
    fireEvent.click(await screen.findByRole("button", { name: "Try again" }));
    fireEvent.change(search, { target: { value: "nig" } });
    pick(/Night shift/);
    expect(search).toHaveProperty("value", "");
    expect(await screen.findByRole("button", { name: "Download only.txt" })).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "0 read" })[0]!);
    expect(screen.getByText("Nobody yet")).toBeTruthy();
  });

  it("starts a chat with one person", async () => {
    serveChat();
    open();
    await screen.findByText("Need the payout file");
    press("New chat");
    press("Back to chats");
    press("New chat");
    fireEvent.submit(screen.getByLabelText("Find a colleague").closest("form")!);
    const people = await screen.findByRole("list", { name: "Colleagues" });
    expect(within(people).queryByText("Ada")).toBeNull();
    fireEvent.change(screen.getByLabelText("Find a colleague"), { target: { value: "zz" } });
    expect(screen.getByText("No colleague has this name.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Find a colleague"), { target: { value: "ni" } });
    press("Nia Finance");
    expect(await chat("Nia")).toBeTruthy();
    expect(await screen.findByText("Sent")).toBeTruthy();
  });

  it("creates a group, and changes its people", async () => {
    let roster = group;
    serveChat((url, request) => {
      if (url.pathname.endsWith("/threads")) return json([team, direct, roster]);
      if (request.method === "DELETE") roster = { ...group, members: group.members.slice(0, 1) };
      return undefined;
    });
    open();
    await screen.findByText("Need the payout file");
    press("New chat");
    press("Group");
    fireEvent.submit(screen.getByLabelText("Group name").closest("form")!);
    expect(sent("POST /api/v1/team-chat/groups")).toBe(0);
    fireEvent.change(screen.getByLabelText("Group name"), { target: { value: "Ops" } });
    expect(screen.getByRole("button", { name: "Create group" })).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: /Nia/ }));
    fireEvent.click(screen.getByRole("checkbox", { name: /Nia/ }));
    fireEvent.click(screen.getByRole("checkbox", { name: /Nia/ }));
    press("Create group with 1");
    await chat("Night shift");

    press("People, 2");
    press("Close people");
    press("People, 2");
    fireEvent.change(screen.getByLabelText("Add a person"), { target: { value: "sam" } });
    await enabled("Add");
    press("Add");
    await waitFor(() => expect(screen.getByLabelText("Add a person")).toHaveProperty("value", ""));
    press("Remove Nia");
    fireEvent.click(await screen.findByRole("button", { name: "Remove person" }));
    await waitFor(() => expect(screen.queryByRole("button", { name: "Remove Nia" })).toBeNull());
    press("Leave group");
    expect(await screen.findByRole("heading", { name: "Leave Night shift?" })).toBeTruthy();
  });

  it("keeps the chosen person when adding fails", async () => {
    serveChat((url, request) =>
      request.method === "POST" && url.pathname.endsWith("/members")
        ? json({ detail: "That person cannot use Team Chat." }, 400)
        : undefined,
    );
    open();
    await screen.findByText("Need the payout file");
    pick(/Night shift/);
    press("People, 2");
    fireEvent.change(screen.getByLabelText("Add a person"), { target: { value: "sam" } });
    press("Add");
    expect(await screen.findByText("That person cannot use Team Chat.")).toBeTruthy();
    expect(screen.getByLabelText("Add a person")).toHaveProperty("value", "sam");
  });

  it("follows new messages at the end, and only offers them further up", async () => {
    let rows: object[] = [mine];
    serveChat((url, request) =>
      url.pathname === TEAM && request.method === "GET" ? json(rows) : undefined,
    );
    const { store } = open();
    await screen.findByText("Need the payout file");
    const log = screen.getByRole("log");
    Object.defineProperty(log, "scrollHeight", { value: 2000 });
    Object.defineProperty(log, "clientHeight", { value: 500 });
    const arrive = async (row: { id: string; body: string }) => {
      rows = [...rows, row];
      act(() => void store.dispatch(chatTick()));
      await screen.findByText(row.body);
    };
    await arrive({ ...theirs, id: "n1", body: "One" });
    expect(log.scrollTop).toBe(2000);
    log.scrollTop = 100;
    fireEvent.scroll(log);
    expect(screen.getByRole("button", { name: "Latest" })).toBeTruthy();
    const reads = sent("POST /api/v1/team-chat/threads/team/read");
    act(() => void store.dispatch(chatTick()));
    await waitFor(() => expect(sent("POST /api/v1/team-chat/threads/team/read")).toBe(reads + 1));
    expect(screen.getByRole("button", { name: "Latest" })).toBeTruthy();
    await arrive({ ...theirs, id: "n2", body: "Two" });
    expect(log.scrollTop).toBe(100);
    press("New messages");
    fireEvent.scroll(log);
    expect(screen.queryByRole("button", { name: "New messages" })).toBeNull();
    log.scrollTop = 100;
    fireEvent.scroll(log);
    await arrive({ ...mine, id: "n3", body: "Three" });
    expect(log.scrollTop).toBe(2000);
  });

  it("shows the chats or the conversation on a narrow screen", async () => {
    window.innerWidth = 390;
    serveChat();
    const { store } = open();
    await screen.findByText("Need the payout file");
    await waitFor(() => expect(sent("POST /api/v1/team-chat/threads/team/read")).toBe(1));
    press("All chats");
    act(() => void store.dispatch(chatTick()));
    await waitFor(() => expect(sent("GET /api/v1/team-chat/people")).toBe(2));
    // Nobody sees the conversation now, so nothing in it becomes read.
    expect(sent("POST /api/v1/team-chat/threads/team/read")).toBe(1);
    pick(/^Nia/);
    const room = await chat("Nia");
    expect(room.contains(document.activeElement)).toBe(true);
    expect(document.activeElement).not.toBe(field("Nia"));
  });

  it("does not mark a chat read when its answer comes after it was left", async () => {
    const answer = held();
    serveChat((url, request) =>
      url.pathname === TEAM && request.method === "GET" ? answer.ask() : undefined,
    );
    open();
    await answer.started();
    pick(/^Nia/);
    expect(await screen.findByText("Sent")).toBeTruthy();
    await act(async () => answer.send(json([mine])));
    expect(screen.queryByRole("button", { name: "1 read" })).toBeNull();
    expect(sent("POST /api/v1/team-chat/threads/team/read")).toBe(0);
  });

  it("leaves the open chat alone when an older one answers a sent message", async () => {
    const answer = held();
    serveChat((url, request) =>
      url.pathname === TEAM && request.method === "POST" ? answer.ask() : undefined,
    );
    open();
    await screen.findByText("Need the payout file");
    const loads = sent(`GET ${TEAM}`);
    type("Team", "Hello");
    press("Send");
    pick(/^Nia/);
    expect(await screen.findByText("Sent")).toBeTruthy();
    await act(async () => answer.send(json(mine)));
    expect(sent(`GET ${TEAM}`)).toBe(loads);
    expect(screen.getByText("Sent")).toBeTruthy();
  });

  it("shows an empty chat, and a failed read mark changes nothing", async () => {
    serveChat((url, request) => {
      if (url.pathname.endsWith("/read")) return json({ detail: "No" }, 500);
      if (url.pathname.endsWith("/messages") && request.method === "GET") return json([]);
      if (url.pathname.endsWith("/threads")) {
        return json([{ ...team, preview: "", lastMessageAt: null }]);
      }
      return undefined;
    });
    open();
    expect(await screen.findByRole("heading", { name: "No messages yet" })).toBeTruthy();
    expect(screen.queryByText("No")).toBeNull();
  });

  it("loads a chat again after an error", async () => {
    let down = true;
    serveChat((url) => (url.pathname === TEAM && down ? json({ detail: "Down" }, 500) : undefined));
    open();
    expect(await screen.findByText("Down")).toBeTruthy();
    down = false;
    press("Try again");
    expect(await screen.findByText("Need the payout file")).toBeTruthy();
  });

  it("loads the chats and the colleagues again after an error", async () => {
    let down = true;
    serveChat((url) =>
      down && /threads$|people$/.test(url.pathname) ? json({ detail: "Down" }, 500) : undefined,
    );
    open();
    expect(await screen.findByText("Down")).toBeTruthy();
    press("New chat");
    await screen.findByText("Down");
    down = false;
    press("Try again");
    expect(await screen.findByRole("list", { name: "Colleagues" })).toBeTruthy();
    press("Back to chats");
    press("Try again");
    expect(await screen.findByText("Need the payout file")).toBeTruthy();
  });

  it("works without a signed-in account, and ignores an answer that is not a list", async () => {
    serveChat((url) =>
      url.pathname === "/api/v1/team-chat/people" ? json({ nope: true }) : undefined,
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <TeamChatPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Need the payout file")).toBeTruthy();
    press("New chat");
    expect(await screen.findByText("No colleague has this name.")).toBeTruthy();
  });

  it("shows when a colleague has seen a message", async () => {
    serveChat((url, request) =>
      url.pathname.includes("/direct/") && request.method === "GET" ? json([mine]) : undefined,
    );
    open();
    await screen.findByText("Need the payout file");
    pick(/^Nia/);
    expect(await screen.findByText("Seen")).toBeTruthy();
  });

  it("shows who is in the Team room, which nobody can change", async () => {
    serveChat((url) =>
      url.pathname.endsWith("/threads") ? json([{ ...team, members: people }]) : undefined,
    );
    open();
    fireEvent.click(await screen.findByRole("button", { name: "People, 3" }));
    const panel = screen.getByRole("complementary", { name: "People in this chat" });
    expect(within(panel).getByText("Sam")).toBeTruthy();
    expect(within(panel).queryByRole("button", { name: /Remove|Leave|Add/ })).toBeNull();
  });
});
