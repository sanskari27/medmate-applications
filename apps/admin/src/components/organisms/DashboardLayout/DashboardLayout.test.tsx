import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import { createAppStore } from "@/store";
import { signInAs } from "../../../../test-rights";
import { DashboardLayout } from "./DashboardLayout";

const fetchMock = vi.fn(async (_input: RequestInfo | URL) => Response.json({ total: 4 }));

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  fetchMock.mockReset();
  fetchMock.mockImplementation(async () => Response.json({ total: 4 }));
  sessionStorage.clear();
});

function show(address = "/dashboard") {
  vi.stubGlobal("fetch", fetchMock);
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[address]}>
        <Routes>
          <Route
            element={
              <DashboardLayout
                items={[
                  { path: "/dashboard", label: "Home", group: "Today" },
                  { path: "/leads", label: "Leads", group: "Growth and support", queue: "leads" },
                ]}
                displayName="Ada"
                roleLabel="Admin"
                onSignOut={() => {}}
              />
            }
          >
            <Route path="/dashboard" element={<p>Home page</p>} />
            <Route path="/leads" element={<p>Leads page</p>} />
            <Route path="/account" element={<p>Account page</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

const WARNING = "Alerts cannot reach you, because you have no confirmed email address.";

/** A signed-in admin. `emailConfirmed` is missing in an older stored session. */
function admin(emailConfirmed?: boolean) {
  signInAs("admin");
  const saved = JSON.parse(sessionStorage.getItem(SESSION_STORAGE_KEY)!) as {
    session: { account: { emailConfirmed?: boolean } };
  };
  saved.session.account.emailConfirmed = emailConfirmed;
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(saved));
}

describe("DashboardLayout", () => {
  // 01 ACC-14
  it("warns an admin without a confirmed address, on every page but the account", () => {
    admin(false);
    show();
    expect(within(screen.getByRole("status")).getByText(WARNING)).toBeTruthy();
    const add = screen.getByRole("link", { name: "Add your address" });
    fireEvent.click(add);
    expect(screen.getByText("Account page")).toBeTruthy();
    expect(screen.queryByText(WARNING)).toBeNull();
  });

  it("says nothing when the address is confirmed or not known", () => {
    for (const confirmed of [true, undefined]) {
      admin(confirmed);
      show();
      expect(screen.queryByText(WARNING)).toBeNull();
      cleanup();
    }
  });

  // 01 ACC-14
  it("warns a member of staff without a confirmed address too", () => {
    signInAs("support");
    const saved = JSON.parse(sessionStorage.getItem(SESSION_STORAGE_KEY)!) as {
      session: { account: { emailConfirmed?: boolean } };
    };
    saved.session.account.emailConfirmed = false;
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(saved));
    show();
    expect(screen.getByText(WARNING)).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalledWith(
      expect.objectContaining({ url: expect.stringContaining("recovery-codes") as string }),
    );
  });

  // 01 ACC-13
  it("tells an admin without recovery codes, and nobody else", async () => {
    const answer = fetchMock.getMockImplementation()!;
    let codes = () => Response.json({ left: 0, createdAt: null });
    fetchMock.mockImplementation(async () => codes() as never);
    admin(true);
    show();
    fireEvent.click(await screen.findByRole("link", { name: "Create recovery codes" }));
    expect(screen.queryByText(/You have no recovery codes/)).toBeNull();
    cleanup();
    codes = () => Response.json({ detail: "No" }, { status: 500 }) as never;
    admin(true);
    show();
    await vi.waitFor(() => expect(fetchMock.mock.calls.length).toBeGreaterThan(1));
    expect(screen.queryByText(/You have no recovery codes/)).toBeNull();
    fetchMock.mockImplementation(answer);
  });

  it("counts the queues of the menu, and puts the focus on a new page", async () => {
    show();
    const main = screen.getByRole("main");
    expect(document.activeElement).not.toBe(main);
    fireEvent.click(await screen.findByRole("link", { name: /Leads.*, 4 waiting/ }));
    expect(screen.getByText("Leads page")).toBeTruthy();
    expect(document.activeElement).toBe(main);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("opens and closes the menu of a narrow screen with the keyboard", () => {
    show();
    const menu = screen.getByRole("button", { name: "Menu" });
    fireEvent.keyDown(menu, { key: "Escape" });
    fireEvent.click(menu);
    expect(menu.getAttribute("aria-expanded")).toBe("true");
    expect(screen.getByRole("main").parentElement!.hasAttribute("inert")).toBe(true);
    expect(document.activeElement).toBe(screen.getByRole("link", { name: "Home" }));
    fireEvent.keyDown(document.activeElement!, { key: "x" });
    fireEvent.keyDown(document.activeElement!, { key: "Escape" });
    expect(document.activeElement).toBe(menu);
    expect(screen.queryByRole("button", { name: "Close menu" })).toBeNull();
    fireEvent.click(menu);
    fireEvent.click(screen.getByRole("button", { name: "Close menu" }));
    expect(menu.getAttribute("aria-expanded")).toBe("false");
  });

  it("lets the keyboard skip the menu", () => {
    show();
    fireEvent.click(screen.getByRole("link", { name: "Skip to the page" }));
    expect(document.activeElement).toBe(screen.getByRole("main"));
  });

  it("closes the menu of a narrow screen for the page that is open already", () => {
    show();
    const menu = screen.getByRole("button", { name: "Menu" });
    fireEvent.click(menu);
    fireEvent.click(screen.getByRole("link", { name: "Home" }));
    expect(menu.getAttribute("aria-expanded")).toBe("false");
    expect(document.activeElement).toBe(screen.getByRole("main"));
  });

  it("plays a tone for a new Team Chat message and shows the unread count", async () => {
    const play = vi.fn();
    vi.stubGlobal(
      "AudioContext",
      class {
        currentTime = 0;
        destination = {};
        createOscillator() {
          return {
            frequency: { value: 0 },
            connect() {},
            start: play,
            stop() {},
            onended: null,
          };
        }
        createGain() {
          return { gain: { value: 0 }, connect() {} };
        }
        close() {}
      },
    );
    class FakeSocket {
      static made: FakeSocket[] = [];
      onopen: (() => void) | null = null;
      onmessage: ((event: { data: unknown }) => void) | null = null;
      onclose: (() => void) | null = null;
      constructor() {
        FakeSocket.made.push(this);
      }
      send() {}
      close() {
        this.onclose?.();
      }
    }
    vi.stubGlobal("WebSocket", FakeSocket);
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url =
        typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
      if (url.includes("/team-chat/threads")) {
        return Response.json([
          {
            id: "team",
            kind: "team",
            name: "Team",
            unread: 3,
            preview: "",
            lastMessageAt: null,
            members: [],
          },
        ]);
      }
      return Response.json({ total: 4 });
    });
    signInAs("admin");
    vi.stubGlobal("fetch", fetchMock);
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/dashboard"]}>
          <Routes>
            <Route
              element={
                <DashboardLayout
                  items={[
                    { path: "/dashboard", label: "Home", group: "Today" },
                    { path: "/team-chat", label: "Team Chat", group: "Today" },
                  ]}
                  displayName="Ada"
                  roleLabel="Admin"
                  onSignOut={() => {}}
                />
              }
            >
              <Route path="/dashboard" element={<p>Home page</p>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("link", { name: /Team Chat.*, 3 waiting/ })).toBeTruthy();
    FakeSocket.made[0]?.onmessage?.({
      data: JSON.stringify({
        type: "message.created",
        message: { authorId: "other" },
      }),
    });
    expect(play).toHaveBeenCalled();
    FakeSocket.made[0]?.onmessage?.({
      data: JSON.stringify({
        type: "message.created",
        message: { authorId: "account-id" },
      }),
    });
    FakeSocket.made[0]?.onmessage?.({ data: JSON.stringify({ type: "thread.updated" }) });
  });

  it("gives the page back when the window becomes wide while the menu is open", () => {
    const width = window.innerWidth;
    show();
    const menu = screen.getByRole("button", { name: "Menu" });
    fireEvent.click(menu);
    window.innerWidth = 1099;
    fireEvent(window, new Event("resize"));
    expect(menu.getAttribute("aria-expanded")).toBe("true");
    window.innerWidth = 1100;
    fireEvent(window, new Event("resize"));
    expect(menu.getAttribute("aria-expanded")).toBe("false");
    window.innerWidth = width;
  });
});
