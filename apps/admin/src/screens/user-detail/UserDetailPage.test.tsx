import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { file, json, openPage, reasonCodes, serve } from "../../../test-page";
import { LOOK_EVERY } from "@/libs/hooks/useReloadAt/useReloadAt";
import { formatWhen } from "@/libs/utils/orders/model";
import { usersService } from "@/services/users";
import { UserDetailPage } from "./UserDetailPage";

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const at = "2026-12-24T04:00:00Z";
const row = {
  id: "staff-1",
  displayName: "Nia",
  phone: "••••••0001",
  accountType: "staff",
  roles: ["support"],
  state: "active",
  suspendedUntil: null,
  lastSignInAt: at,
  createdAt: at,
  createdBy: "Ada",
  registration: null,
};
const until = "2026-12-25T04:00:00Z";
const staff = {
  suspendUntil: until,
  suspendAgainAt: null as string | null,
  person: row,
  email: "ni•••@shop.in",
  emailConfirmed: true,
  work: {
    cases: [{ id: "case-1", ticket: "TKT-1", subject: "Late order" }],
    sheets: [{ id: "sheet-1", name: "Care opening" }],
  },
  devices: [
    { name: "Mac", signedInAt: at, current: true },
    { name: null, signedInAt: null, current: false },
  ],
  suspension: null,
  removalId: null,
  enableId: null,
  registration: null,
};
const admin = {
  ...staff,
  person: { ...row, accountType: "admin", roles: [] },
  work: { cases: [], sheets: [] },
  recoveryCodes: 4,
};
const suspended = (byId: string) => ({
  ...admin,
  person: { ...admin.person, state: "suspended", suspendedUntil: "2026-12-25T04:00:00Z" },
  suspension: { byId, by: "Om", at, until: "2026-12-25T04:00:00Z", reason: "fraud", note: "Call" },
});
const guide = {
  roles: [
    { key: "support", label: "Support" },
    { key: "admin", label: "Admin" },
    { key: "pharmacist", label: "Pharmacist" },
  ],
  rights: [
    { key: "support:read", area: "Support cases", roles: ["support", "admin"] },
    { key: "support:act", area: "Support cases", roles: ["support", "admin"] },
  ],
};

type Post = (path: string, body: unknown) => Response | undefined;

function show(
  data: unknown,
  { role = "admin", post = (() => undefined) as Post, id = "staff-1" } = {},
) {
  let body = data;
  const calls = serve((url, request, sent) => {
    if (url.pathname === "/staff/role-guide") return json(guide);
    if (url.pathname.endsWith("/reason-codes")) return json(reasonCodes);
    if (url.pathname.endsWith("/registration/proof")) return file("application/pdf");
    if (request.method === "GET") return json(body);
    return post(url.pathname, sent);
  });
  const page = openPage(`/users/${id}`, { "/users/:staffId": <UserDetailPage /> }, role);
  return { ...page, calls, set: (next: unknown) => (body = next) };
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const inDialog = () => within(screen.getByRole("dialog"));
/** A dialog opens a moment after its button is pressed. */
const open = async (name: string) => {
  press(name);
  await screen.findByRole("dialog");
};
const confirm = (name: string) => fireEvent.click(inDialog().getByRole("button", { name }));
const reason = (text: string) =>
  fireEvent.change(inDialog().getByRole("textbox", { name: /Reason|Note/ }), {
    target: { value: text },
  });
async function chooseReason() {
  await inDialog().findByRole("option", { name: "Suspected fraud" });
  fireEvent.change(inDialog().getByRole("combobox"), { target: { value: "fraud" } });
}
const writes = (calls: [string, unknown?][]) => calls.filter(([line]) => !line.startsWith("GET"));

describe("UserDetailPage", () => {
  it("shows the person, what the roles allow, open work and devices", async () => {
    show(staff, {
      post: () => json({ value: "+919800000001" }),
    });
    expect(await screen.findByRole("heading", { level: 1, name: "Nia" })).toBeTruthy();
    expect(screen.getByText("ni•••@shop.in (confirmed)")).toBeTruthy();
    expect(await screen.findByText("Support cases: Read, Act")).toBeTruthy();
    expect(screen.getByRole("link", { name: "TKT-1" }).getAttribute("href")).toBe(
      "/support/cases/case-1",
    );
    expect(screen.getByRole("link", { name: "Care opening" }).getAttribute("href")).toBe(
      "/inventory-prep/sheet-1",
    );
    expect(screen.getAllByText("Unknown")).toHaveLength(2);
    // fix round 1, web minor 2
    expect(screen.getByText("Mac (this device)")).toBeTruthy();
    await open("Show mobile of Nia");
    reason("Call back");
    confirm("Show number");
    expect(await screen.findByText("+919800000001")).toBeTruthy();
  });

  // 01 AC-4
  it("gives compliance no button", async () => {
    show(staff, { role: "compliance" });
    expect(await screen.findByRole("heading", { level: 1, name: "Nia" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Disable|Change|End all|Show mobile/ })).toBeNull();
  });

  // 01 ACC-3
  it("changes roles only with a reason, and a name without one", async () => {
    const { calls } = show(staff, { post: () => json(staff) });
    await screen.findByRole("button", { name: "Change roles" });
    await open("Change roles");
    fireEvent.change(inDialog().getByLabelText("Name"), { target: { value: "Nia B" } });
    confirm("Save roles");
    expect(await screen.findByText("The changes are saved.")).toBeTruthy();
    await open("Change roles");
    fireEvent.click(inDialog().getByRole("checkbox", { name: "Sales" }));
    confirm("Save roles");
    expect(inDialog().getByText("Write why the roles change")).toBeTruthy();
    fireEvent.change(inDialog().getByLabelText("Reason"), { target: { value: "Moved to sales" } });
    confirm("Save roles");
    await waitFor(() => expect(writes(calls)).toHaveLength(2));
    expect(writes(calls)).toEqual([
      ["PATCH /staff/staff-1", { displayName: "Nia B" }],
      [
        "PATCH /staff/staff-1",
        { displayName: "Nia", subtypes: ["sales", "support"], reason: "Moved to sales" },
      ],
    ]);
  });

  // 01 ACC-4 AC-7
  it("lists the open work before it disables", async () => {
    const { calls } = show(staff, { post: () => json(staff) });
    await screen.findByRole("button", { name: "Disable" });
    await open("Disable");
    expect(inDialog().getByText(/go back to the queue/)).toBeTruthy();
    expect(inDialog().getByText("TKT-1 Late order")).toBeTruthy();
    expect(inDialog().getByText(/move to you/)).toBeTruthy();
    expect(inDialog().getByText("Care opening")).toBeTruthy();
    await chooseReason();
    confirm("Disable account");
    expect(await screen.findByText("Nia is disabled.")).toBeTruthy();
    expect(writes(calls)).toEqual([
      ["POST /staff/staff-1/disable", { reasonCode: "fraud", note: "" }],
    ]);
  });

  // 01 ACC-5 ACC-8
  it("enables a disabled person and ends sessions, each with a reason", async () => {
    const off = { ...staff, person: { ...row, state: "disabled" }, work: admin.work };
    const { calls, set } = show(off, { post: () => json(null) });
    await screen.findByRole("button", { name: "Enable" });
    expect(screen.queryByRole("button", { name: "Disable" })).toBeNull();
    expect(screen.queryByRole("button", { name: "End all sessions" })).toBeNull();
    await open("Enable");
    expect(inDialog().getByText(/Old sessions stay ended/)).toBeTruthy();
    reason("Back from leave");
    set(staff);
    confirm("Enable account");
    expect(await screen.findByText("Nia is enabled.")).toBeTruthy();
    await open("End all sessions");
    expect(inDialog().getByText(/2 devices are signed out/)).toBeTruthy();
    reason("Lost phone");
    confirm("End all sessions");
    expect(await screen.findByText("All sessions of Nia are ended.")).toBeTruthy();
    expect(writes(calls)).toEqual([
      ["POST /staff/staff-1/enable", { reason: "Back from leave" }],
      ["POST /staff/staff-1/sessions/end", { reason: "Lost phone" }],
    ]);
  });

  // 01 AC-6
  it("shows the refusal of the server as it is", async () => {
    show(admin, {
      post: () => json({ detail: "At least one active admin must stay." }, 409),
    });
    await screen.findByRole("button", { name: "Ask to remove" });
    await open("Ask to remove");
    expect(inDialog().getByText(/Another admin must agree/)).toBeTruthy();
    await chooseReason();
    confirm("Ask to remove");
    expect(await inDialog().findByText("At least one active admin must stay.")).toBeTruthy();
  });

  // 01 AC-10
  it("suspends an admin at once and says what happens", async () => {
    const { calls, set } = show(admin, { post: () => json(admin) });
    await screen.findByRole("button", { name: "Suspend now" });
    expect(screen.getByText("4")).toBeTruthy();
    // fix round 2, web N4: the clock of the server counts, at the moment of the question.
    set({ ...admin, suspendUntil: "2027-03-01T04:00:00Z" });
    await open("Suspend now");
    const end = formatWhen("2027-03-01T04:00:00Z");
    await waitFor(() => expect(screen.getByRole("dialog").textContent).toContain(end));
    // fix round 1, I5
    const said = screen.getByRole("dialog").textContent;
    expect(said).toContain("Nia is signed out at once. All admins get an email.");
    expect(said).toContain(`Access returns by itself after 24 hours, on ${end}`);
    expect(said).toContain("You can end the suspension earlier on this page.");
    expect(said).toMatch(/Another admin can confirm the suspension\. Then the account is disabled/);
    expect(said).toContain("the person who controls the server can confirm it");
    expect(said).toContain("You cannot suspend Nia again for 7 days");
    await chooseReason();
    confirm("Suspend now");
    expect(await screen.findByText("Nia is suspended for 24 hours.")).toBeTruthy();
    expect(writes(calls)[0]).toEqual([
      "POST /staff/staff-1/suspend",
      { reasonCode: "fraud", note: "" },
    ]);
  });

  // 01 ACC-7
  it("asks to remove, and then links to the waiting request", async () => {
    const receipt = { id: "r-1", title: "Remove an admin", expiresAt: at, runsAt: null };
    const { set } = show(admin, { post: () => json(receipt, 202) });
    await screen.findByRole("button", { name: "Ask to remove" });
    await open("Ask to remove");
    // fix round 1, web minor 4
    const said = screen.getByRole("dialog").textContent;
    expect(said).toMatch(
      /disabled, all sessions end, the recovery codes are deleted.+to the queue/,
    );
    expect(said).toContain("When you and Nia are the only admins, Nia is the one who must agree.");
    // fix round 2, web N1: after this only one admin can be left.
    expect(said).toMatch(
      /To undo it, somebody asks to enable.+another admin agrees\. When only one active admin is left, it happens after 24 hours/,
    );
    await chooseReason();
    set({ ...admin, removalId: "r-1" });
    confirm("Ask to remove");
    expect(await screen.findByText(/"Remove an admin" was sent for approval/)).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open the request" }).getAttribute("href")).toBe(
      "/approvals/r-1",
    );
    expect(screen.queryByRole("button", { name: "Ask to remove" })).toBeNull();
  });

  it("lets another admin confirm a suspension, but not the one who suspended", async () => {
    const { calls } = show(suspended("other"), { post: () => json(admin) });
    await screen.findByRole("button", { name: "Confirm the removal" });
    expect(screen.getByText(/Suspended by Om/).textContent).toContain("Fraud: Call");
    expect(screen.queryByRole("button", { name: "Suspend now" })).toBeNull();
    await open("Confirm the removal");
    // fix round 1, web minor 5
    expect(inDialog().getByText(/recovery codes are deleted/)).toBeTruthy();
    expect(inDialog().getByText(/When only one active admin is left, it happens/)).toBeTruthy();
    confirm("Confirm the removal");
    expect(await screen.findByText("Nia is removed.")).toBeTruthy();
    expect(writes(calls)).toEqual([["POST /staff/staff-1/suspend/confirm"]]);
    cleanup();
    show(suspended("account-id"));
    await screen.findByRole("heading", { level: 1, name: "Nia" });
    expect(screen.queryByRole("button", { name: "Confirm the removal" })).toBeNull();
  });

  // fix round 1, I5
  it("lets the one who suspended end the suspension, and nobody else", async () => {
    const { calls, set } = show(suspended("account-id"), { post: () => json(admin.person) });
    await screen.findByRole("button", { name: "End the suspension" });
    await open("End the suspension");
    const said = screen.getByRole("dialog").textContent;
    expect(said).toContain("The sessions from before stay ended.");
    expect(said).toContain("You cannot suspend Nia again until 7 days after you did it.");
    confirm("End the suspension");
    expect(writes(calls)).toEqual([]);
    reason("My mistake");
    set(admin);
    confirm("End the suspension");
    expect(await screen.findByText("The suspension of Nia is ended.")).toBeTruthy();
    expect(writes(calls)).toEqual([["POST /staff/staff-1/suspend/lift", { reason: "My mistake" }]]);
    cleanup();
    show(suspended("other"));
    await screen.findByRole("button", { name: "Confirm the removal" });
    expect(screen.queryByRole("button", { name: "End the suspension" })).toBeNull();
  });

  // fix round 2, web N3
  it("names the day of the next suspension in place of a button that the server refuses", async () => {
    vi.useFakeTimers({ now: Date.parse(at), shouldAdvanceTime: true });
    const { set } = show({ ...admin, suspendAgainAt: until });
    expect((await screen.findByText(/You suspended this admin less than 7/)).textContent).toContain(
      `You can do it again on ${formatWhen(until)}.`,
    );
    expect(screen.queryByRole("button", { name: "Suspend now" })).toBeNull();
    expect(screen.getByRole("button", { name: "Ask to remove" })).toBeTruthy();
    // fix round 3, web N5: no dialog names the button either.
    for (const name of ["Ask to remove", "End all sessions"]) {
      await open(name);
      expect(screen.getByRole("dialog").textContent).not.toContain("Suspend now");
      press("Go back");
    }
    set(admin);
    await act(() => vi.advanceTimersByTimeAsync(86_400_000 + LOOK_EVERY));
    expect(await screen.findByRole("button", { name: "Suspend now" })).toBeTruthy();
    for (const name of ["Ask to remove", "End all sessions"]) {
      await open(name);
      expect(screen.getByRole("dialog").textContent).toContain('use "Suspend now"');
      press("Go back");
    }
    cleanup();
    show({ ...suspended("account-id"), suspendAgainAt: until });
    await screen.findByText(/Suspended by Om/);
    expect(screen.queryByText(/You suspended this admin less than 7/)).toBeNull();
    cleanup();
    show(suspended("other"));
    await screen.findByText(/Suspended by Om/);
    await open("Ask to remove");
    expect(screen.getByRole("dialog").textContent).not.toContain("Suspend now");
  });

  // fix round 1, web minor 3
  it("shows by itself that a suspension is over", async () => {
    vi.useFakeTimers({ now: Date.parse(at), shouldAdvanceTime: true });
    const { set } = show(suspended("other"));
    await screen.findByText(/Suspended by Om/);
    set(admin);
    await act(() => vi.advanceTimersByTimeAsync(86_400_000 + LOOK_EVERY));
    await waitFor(() => expect(screen.queryByText(/Suspended by Om/)).toBeNull());
    expect(screen.getByRole("button", { name: "Suspend now" })).toBeTruthy();
  });

  // fix round 1, I1
  it("asks a second person to enable an admin, and then links to the request", async () => {
    const off = { ...admin, person: { ...admin.person, state: "disabled" } };
    const receipt = { id: "r-2", title: "Enable an admin", expiresAt: at, runsAt: null };
    const { calls, set } = show(off, { post: () => json(receipt, 202) });
    await screen.findByRole("button", { name: "Ask to enable" });
    expect(screen.queryByRole("button", { name: "Enable" })).toBeNull();
    await open("Ask to enable");
    const said = screen.getByRole("dialog").textContent;
    expect(said).toContain("Another admin must agree before Nia can sign in again.");
    expect(said).toMatch(/Old sessions stay ended, and there are no recovery codes/);
    reason("Back from leave");
    set({ ...off, enableId: "r-2" });
    confirm("Ask to enable");
    expect(await screen.findByText(/"Enable an admin" was sent for approval/)).toBeTruthy();
    expect(
      screen.getByText("A request to enable this admin waits for another admin."),
    ).toBeTruthy();
    expect(screen.getByRole("link", { name: "Open the request" }).getAttribute("href")).toBe(
      "/approvals/r-2",
    );
    expect(screen.queryByRole("button", { name: "Ask to enable" })).toBeNull();
    expect(writes(calls)).toEqual([
      ["POST /staff/staff-1/enable-request", { reason: "Back from leave" }],
    ]);
  });

  // fix round 1, web minor 13
  it("gives compliance no link to a request that it cannot open", async () => {
    show({ ...admin, removalId: "r-1" }, { role: "compliance" });
    expect(await screen.findByText(/A request to remove this admin waits/)).toBeTruthy();
    expect(screen.queryByRole("link", { name: "Open the request" })).toBeNull();
  });

  // fix round 1, I2
  it("disables an admin who never signed in without a second person", async () => {
    const { calls } = show(
      { ...admin, person: { ...admin.person, state: "invited", lastSignInAt: null } },
      { post: () => json(admin) },
    );
    await screen.findByRole("button", { name: "Disable" });
    expect(screen.queryByRole("button", { name: /Ask to remove|Suspend now/ })).toBeNull();
    await open("Disable");
    expect(inDialog().getByText(/Nia never signed in, so you can do this alone/)).toBeTruthy();
    expect(inDialog().getByText(/When only one active admin is left, it happens/)).toBeTruthy();
    await chooseReason();
    confirm("Disable account");
    expect(await screen.findByText("Nia is disabled.")).toBeTruthy();
    expect(writes(calls)[0]).toEqual([
      "POST /staff/staff-1/disable",
      { reasonCode: "fraud", note: "" },
    ]);
  });

  // fix round 1, I3 and web minor 6
  it("says that ending the sessions of another admin deletes the codes", async () => {
    show({ ...admin, devices: [] });
    await screen.findByRole("button", { name: "End all sessions" });
    await open("End all sessions");
    expect(inDialog().getByText(/No device is signed in now\./)).toBeTruthy();
    expect(inDialog().getByText(/The recovery codes of Nia are deleted too/).textContent).toContain(
      "create new ones on the page Your account",
    );
    // fix round 2, N1
    expect(
      inDialog().getByText(/All admins get an email\. You can do this twice within 24 hours/),
    ).toBeTruthy();
  });

  // EMERGENCY.md, case 2: the first admin of a new system has no name.
  it("changes only the name on the own page", async () => {
    const own = { ...admin, person: { ...admin.person, id: "account-id", displayName: null } };
    const { calls } = show(own, { post: () => json(own), id: "account-id" });
    await screen.findByRole("button", { name: "Change name" });
    await open("Change name");
    expect(screen.getByRole("dialog", { name: "Change name" })).toBeTruthy();
    expect(inDialog().queryByRole("checkbox")).toBeNull();
    fireEvent.change(inDialog().getByLabelText("Name"), { target: { value: "Ada" } });
    confirm("Save name");
    expect(await screen.findByText("The changes are saved.")).toBeTruthy();
    expect(writes(calls)).toEqual([["PATCH /staff/account-id", { displayName: "Ada" }]]);
    cleanup();
    show(own, { role: "compliance", id: "account-id" });
    await screen.findByRole("heading", { level: 1, name: "No name" });
    expect(screen.queryByRole("button", { name: "Change name" })).toBeNull();
  });

  it("offers on the own page only the name and to end all sessions, and then signs out", async () => {
    const own = { ...admin, person: { ...admin.person, id: "account-id" } };
    const { store } = show(own, { post: () => json(null), id: "account-id" });
    await screen.findByRole("button", { name: "End all sessions" });
    expect(
      screen.queryByRole("button", { name: /Suspend now|Ask to remove|Change roles/ }),
    ).toBeNull();
    // fix round 1, web minor 1
    expect(
      screen.getByText(/You cannot change your roles, suspend yourself or remove/),
    ).toBeTruthy();
    await open("End all sessions");
    expect(inDialog().getByText(/This also signs you out here/)).toBeTruthy();
    expect(inDialog().getByText("Your recovery codes keep working.")).toBeTruthy();
    reason("Lost phone");
    confirm("End all sessions");
    await waitFor(() => expect(store.getState().auth.session).toBeNull());
  });

  // 01 ACC-12
  it("warns about a registration, records one, and opens the proof only when asked", async () => {
    const pharmacist = {
      ...staff,
      person: {
        ...row,
        roles: ["pharmacist"],
        registration: { state: "ends_soon", validUntil: "2027-01-10" },
      },
      registration: {
        number: "KA-1",
        council: "Karnataka",
        validUntil: "2027-01-10",
        state: "ends_soon",
        recordedAt: at,
      },
    };
    URL.createObjectURL = vi.fn(() => "blob:proof");
    URL.revokeObjectURL = vi.fn();
    // The multipart body cannot be read back here, so the test looks at what the page passed on.
    const sent = vi.spyOn(usersService, "act");
    const lines: string[] = [];
    // Not `serve`: it reads each body as JSON, and this one is multipart.
    vi.stubGlobal(
      "fetch",
      vi.fn(async (request: Request) => {
        const { pathname } = new URL(request.url);
        lines.push(pathname);
        if (pathname === "/staff/role-guide") return json(guide);
        if (pathname.endsWith("/proof")) return file("application/pdf");
        return json(pharmacist);
      }),
    );
    openPage("/users/staff-1", { "/users/:staffId": <UserDetailPage /> });
    expect(await screen.findByText(/Registration ends on 10 Jan 2027/)).toBeTruthy();
    expect(lines.some((line) => line.endsWith("/proof"))).toBe(false);
    press("Show proof");
    expect(await screen.findByTitle("Registration proof of Nia")).toBeTruthy();
    await open("Change registration");
    fireEvent.change(inDialog().getByLabelText("Registration number"), { target: { value: "" } });
    confirm("Save registration");
    expect(inDialog().getByText("Enter the number, the council and the date")).toBeTruthy();
    fireEvent.change(inDialog().getByLabelText("Registration number"), {
      target: { value: "KA-2" },
    });
    const big = new File(["x"], "a.pdf", { type: "application/pdf" });
    Object.defineProperty(big, "size", { value: 6 * 1024 * 1024 + 1 });
    fireEvent.change(inDialog().getByLabelText("Proof file"), { target: { files: [big] } });
    confirm("Save registration");
    expect(inDialog().getByText("The file can be up to 6 MB")).toBeTruthy();
    fireEvent.change(inDialog().getByLabelText("Proof file"), {
      target: { files: [new File(["x"], "a.pdf", { type: "application/pdf" })] },
    });
    confirm("Save registration");
    expect(await screen.findByText("The registration is saved.")).toBeTruthy();
    const [id, step] = sent.mock.calls[0]!;
    const body = (step as { body: FormData }).body;
    expect([id, step.kind]).toEqual(["staff-1", "registration"]);
    expect(body.get("number")).toBe("KA-2");
    expect(body.get("proof")).toBeTruthy();
    expect(lines.filter((line) => line.endsWith("/registration"))).toHaveLength(1);
    sent.mockRestore();
  });

  it("asks for a proof for the first registration, and says when one ended or is missing", async () => {
    const none = { ...staff, person: { ...row, roles: ["pharmacist"] } };
    show(none);
    await screen.findByText("No registration is recorded.");
    await open("Record registration");
    fireEvent.change(inDialog().getByLabelText("Registration number"), { target: { value: "K" } });
    fireEvent.change(inDialog().getByLabelText("Council"), { target: { value: "KA" } });
    fireEvent.change(inDialog().getByLabelText("Valid until"), {
      target: { value: "2027-05-01" },
    });
    confirm("Save registration");
    expect(inDialog().getByText("Add the proof file")).toBeTruthy();
    confirm("Cancel");
    cleanup();
    show({
      ...none,
      email: null,
      emailConfirmed: false,
      person: {
        ...none.person,
        displayName: null,
        state: "invited",
        lastSignInAt: null,
        registration: { state: "ended", validUntil: "2026-01-10" },
      },
      work: { cases: [], sheets: [] },
      devices: [],
      registration: {
        number: "KA-1",
        council: "Karnataka",
        validUntil: "2026-01-10",
        state: "ended",
        recordedAt: at,
      },
    });
    expect(await screen.findByText(/Registration ended on 10 Jan 2026/)).toBeTruthy();
    expect(screen.getByRole("heading", { level: 1, name: "No name" })).toBeTruthy();
    expect(screen.getByText("No address")).toBeTruthy();
    expect(screen.getByText("No open work.")).toBeTruthy();
    expect(screen.getByText("Not signed in on any device.")).toBeTruthy();
  });

  it("keeps the way back when there is no such account", async () => {
    serve(() => json({ detail: "Not found" }, 404));
    openPage("/users/x", { "/users/:staffId": <UserDetailPage /> });
    expect(await screen.findByRole("button", { name: "Try again" })).toBeTruthy();
    expect(screen.getByRole("link", { name: "Staff" })).toBeTruthy();
  });

  it("lets compliance read a registration, and says what is not confirmed", async () => {
    const data = {
      ...suspended("other"),
      emailConfirmed: false,
      person: { ...suspended("other").person, roles: ["pharmacist"] },
      suspension: { ...suspended("other").suspension, by: null, note: null },
      registration: {
        number: "KA-1",
        council: "Karnataka",
        validUntil: "2028-01-10",
        state: "valid",
        recordedAt: at,
      },
    };
    show(data, { role: "compliance" });
    expect(await screen.findByText("ni•••@shop.in (not confirmed)")).toBeTruthy();
    expect(screen.getByText(/Suspended by an admin/)).toBeTruthy();
    expect(screen.getByText("KA-1")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /registration$/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Confirm the removal" })).toBeNull();
  });

  // 01 ACC-12
  it("changes the pharmacist role of an admin, and keeps a stored proof", async () => {
    const data = {
      ...admin,
      person: { ...admin.person, roles: ["pharmacist"] },
      devices: [staff.devices[0]],
      registration: {
        number: "KA-1",
        council: "Karnataka",
        validUntil: "2028-01-10",
        state: "valid",
        recordedAt: at,
      },
    };
    show(data);
    const sent = vi.spyOn(usersService, "act").mockResolvedValue({});
    await screen.findByRole("button", { name: "Change roles" });
    await open("Change roles");
    expect(inDialog().getAllByRole("checkbox")).toHaveLength(1);
    confirm("Cancel");
    await open("End all sessions");
    expect(inDialog().getByText(/1 device is signed out/)).toBeTruthy();
    confirm("Go back");
    await open("Change registration");
    fireEvent.change(inDialog().getByLabelText("Proof file"), { target: { files: [] } });
    confirm("Save registration");
    expect(await screen.findByText("The registration is saved.")).toBeTruthy();
    expect((sent.mock.calls[0]![1] as { body: FormData }).body.get("proof")).toBeNull();
    sent.mockRestore();
  });
});
