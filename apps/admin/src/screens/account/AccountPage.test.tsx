import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { Link, MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { createAppStore } from "@/store";
import { emailConfirmed } from "@/store/slices/auth";
import { AccountPage } from "./AccountPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const waiting = { email: "new@shop.in", expiresAt: "2026-12-25T04:30:00Z" };

function show(first: unknown, post: (url: URL, body: unknown) => Response | Promise<Response>) {
  const calls = serve((url, request, body) =>
    request.method === "GET" ? json(first) : post(url, body),
  );
  openPage("/account", { "/account": <AccountPage /> }, "support");
  return calls;
}

const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

/** True when the browser would ask before a reload. */
function leavePage() {
  const leaving = new Event("beforeunload", { cancelable: true });
  window.dispatchEvent(leaving);
  return leaving.defaultPrevented;
}

describe("AccountPage", () => {
  // 01 ACC-14
  it("adds an address, keeps a wrong code, and confirms with the right one", async () => {
    const calls = show({ email: null, waiting: null }, (url, body) => {
      if (!url.pathname.endsWith("/confirm")) return json({ email: null, waiting });
      return (body as { code: string }).code === "123456"
        ? json({ email: "new@shop.in", waiting: null })
        : json({ detail: "That code is not right." }, 400);
    });
    expect(await screen.findByText("No address yet")).toBeTruthy();
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("Support")).toBeTruthy();
    type("Email address", " new@shop.in ");
    press("Send code");
    expect(await screen.findByText("new@shop.in", { selector: "strong" })).toBeTruthy();
    expect(screen.getByText(/It works until 25 Dec 2026, 10:00 am\./)).toBeTruthy();
    expect(screen.getByText("A code was sent to new@shop.in.")).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByLabelText("Code"));
    type("Code", "000000");
    press("Confirm address");
    expect(await screen.findByText("That code is not right.")).toBeTruthy();
    expect((screen.getByLabelText("Code") as HTMLInputElement).value).toBe("000000");
    type("Code", "123456");
    press("Confirm address");
    expect(await screen.findByText("Your email address is confirmed.")).toBeTruthy();
    expect(screen.getByLabelText("New email address")).toBeTruthy();
    expect(calls.map(([line, body]) => [line, body])).toContainEqual([
      "POST /staff/me/email",
      { email: "new@shop.in" },
    ]);
  });

  it("sends a new code, or takes another address, while one waits", async () => {
    let refuse = false;
    const calls = show({ email: "old@shop.in", waiting }, () =>
      refuse
        ? json({ detail: "Wait a minute before the next code." }, 429)
        : json({ email: "old@shop.in", waiting }),
    );
    expect(await screen.findByText(/Until then, alerts go to the old address/)).toBeTruthy();
    press("Send a new code");
    expect(await screen.findByText("A code was sent to new@shop.in.")).toBeTruthy();
    refuse = true;
    press("Send a new code");
    expect(await screen.findByText("Wait a minute before the next code.")).toBeTruthy();
    press("Use another address");
    expect(screen.queryByText("Wait a minute before the next code.")).toBeNull();
    type("New email address", "third@shop.in");
    press("Send code");
    expect(await screen.findByText("Wait a minute before the next code.")).toBeTruthy();
    expect(calls.at(-1)).toEqual(["POST /staff/me/email", { email: "third@shop.in" }]);
  });

  it("goes back from another address to the code that waits", async () => {
    show({ email: null, waiting }, () => json({}));
    await screen.findByLabelText("Code");
    press("Use another address");
    press("Type the code for new@shop.in");
    expect(document.activeElement).toBe(screen.getByLabelText("Code"));
    expect(screen.queryByRole("button", { name: /Type the code/ })).toBeNull();
  });

  it("keeps the code field while a request runs", async () => {
    show({ email: null, waiting }, () => new Promise<Response>(() => {}));
    await screen.findByLabelText("Code");
    press("Send a new code");
    press("Use another address");
    expect(screen.getByLabelText("Code")).toBeTruthy();
  });

  it("has no details and changes nothing when nobody is signed in", () => {
    serve(() => json({ email: null, waiting: null }));
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <AccountPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getAllByText("—")).toHaveLength(3);
    const store = createAppStore();
    store.dispatch(emailConfirmed());
    expect(store.getState().auth.session).toBeNull();
  });

  // 01 ACC-13
  it("shows new codes once, keeps them out of the store, and forgets them", async () => {
    let status = { left: 0, createdAt: null as string | null };
    let refuse = true;
    const copied = vi.fn(async (_text: string) => {});
    vi.stubGlobal("navigator", { onLine: true, clipboard: { writeText: copied } });
    serve((url, request) => {
      if (url.pathname === "/staff/me/email") {
        return json({ email: null, waiting: null, proposed: "ada@shop.in" });
      }
      if (request.method === "GET") return json(status);
      if (refuse) return json({ detail: "Try again in a minute." }, 429);
      status = { left: 10, createdAt: "2026-12-24T04:00:00Z" };
      return json({ codes: ["3-K7QF9-XWM2P", "4-AAAAA-BBBBB"] });
    });
    const print = vi.fn();
    vi.stubGlobal("print", print);
    const { store } = openPage("/account", { "/account": <AccountPage /> });
    expect(await screen.findByText("You have no recovery codes yet.")).toBeTruthy();
    expect(((await screen.findByLabelText("Email address")) as HTMLInputElement).value).toBe(
      "ada@shop.in",
    );
    press("Create new codes");
    await screen.findByRole("dialog");
    expect(screen.getByText(/The old codes stop working/)).toBeTruthy();
    const confirm = () =>
      fireEvent.click(
        within(screen.getByRole("dialog")).getByRole("button", { name: "Create new codes" }),
      );
    confirm();
    expect(await screen.findByText("Try again in a minute.")).toBeTruthy();
    refuse = false;
    confirm();
    expect(await screen.findByText("3-K7QF9-XWM2P")).toBeTruthy();
    expect(await screen.findByText(/10 of 10 codes are left/)).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(JSON.stringify(store.getState())).not.toContain("K7QF9");
    expect(JSON.stringify({ ...sessionStorage })).not.toContain("K7QF9");
    press("Print");
    expect(print).toHaveBeenCalled();
    // fix round 1, web minor 9
    press("Copy");
    expect(await screen.findByText("Copied")).toBeTruthy();
    expect(copied).toHaveBeenCalledWith("3-K7QF9-XWM2P\n4-AAAAA-BBBBB");
    // fix round 2, web N2: nobody copied the codes that come now.
    press("Create new codes");
    await screen.findByRole("dialog");
    confirm();
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(screen.queryByText("Copied")).toBeNull();
    copied.mockRejectedValueOnce(new Error("no"));
    press("Copy");
    expect(await screen.findByText("Select the codes to copy them.")).toBeTruthy();
    press("I have stored them");
    expect(screen.queryByText("3-K7QF9-XWM2P")).toBeNull();
    expect(leavePage()).toBe(false);
  });

  // fix round 1, web minor 7
  it("says that the old codes may be dead when the answer is lost", async () => {
    let status = { left: 4, createdAt: "2026-12-01T04:00:00Z" };
    serve((url, request) => {
      if (url.pathname === "/staff/me/email") return json({ email: "a@shop.in", waiting: null });
      if (request.method === "GET") return json(status);
      status = { left: 10, createdAt: "2026-12-24T04:00:00Z" };
      return Promise.reject(new TypeError("network"));
    });
    openPage("/account", { "/account": <AccountPage /> });
    await screen.findByText(/4 of 10 codes are left/);
    press("Create new codes");
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Create new codes" }),
    );
    expect(await screen.findByText(/The old codes may have stopped working already/)).toBeTruthy();
    expect(screen.getByText(/10 of 10 codes are left.+24 Dec 2026/)).toBeTruthy();
    expect(screen.getByText(/If you do not have this list, create new codes/)).toBeTruthy();
  });

  // fix round 1, web minor 8
  it("asks before shown codes are lost", async () => {
    serve((url, request) => {
      if (url.pathname === "/staff/me/email") return json({ email: "a@shop.in", waiting: null });
      if (request.method === "GET") return json({ left: 10, createdAt: "2026-12-24T04:00:00Z" });
      return json({ codes: ["3-K7QF9-XWM2P"] });
    });
    const page = openPage("/account", {
      "/account": (
        <>
          <Link to="/orders">Orders</Link>
          <AccountPage />
        </>
      ),
    });
    await screen.findByText(/10 of 10 codes are left/);
    expect(leavePage()).toBe(false);
    press("Create new codes");
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Create new codes" }),
    );
    await screen.findByText("3-K7QF9-XWM2P");
    expect(leavePage()).toBe(true);
    fireEvent.click(screen.getByRole("link", { name: "Orders" }));
    const asked = within(await screen.findByRole("dialog", { name: "Have you stored the codes?" }));
    expect(asked.queryByRole("button", { name: "Save" })).toBeNull();
    fireEvent.click(asked.getByRole("button", { name: "Stay" }));
    expect(screen.getByText("3-K7QF9-XWM2P")).toBeTruthy();
    expect(page.address()).toBe("/account");
    fireEvent.click(screen.getByRole("link", { name: "Orders" }));
    fireEvent.click(await screen.findByRole("button", { name: "Leave" }));
    expect(await screen.findByText("Another page")).toBeTruthy();
  });
});
