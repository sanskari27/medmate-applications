import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { displayDateTime } from "@/libs/utils/dateUtils";
import type { SupportCase, SupportMessage } from "@/libs/utils/support/model";
import { file, held, json, openPage, serve } from "../../../test-page";
import { SupportCasePage } from "./SupportCasePage";

const message: SupportMessage = {
  id: "m1",
  authorId: "owner",
  authorName: "Ada",
  body: "One line is wrong.",
  hasImage: false,
  createdAt: "2026-11-12T10:05:00Z",
};
const waiting: SupportCase = {
  id: "case-1",
  ticketNumber: "TKT-4",
  pharmacyId: "pharmacy-1",
  pharmacyName: "Sri Sai Medicals",
  subject: "GST rate",
  category: "Billing",
  status: "waiting",
  assigneeId: null,
  assigneeName: null,
  createdAt: "2026-11-12T10:00:00Z",
  resolvedAt: null,
  messages: [message],
};
const other = { ...waiting, id: "case-2", ticketNumber: "TKT-5", subject: "Late rider" };

class Socket {
  close() {}
}

function show(
  item: SupportCase,
  {
    role = "support",
    post = () => json({}),
    image = () => file("image/jpeg"),
    queue = [],
  }: {
    role?: string;
    post?: (action: string, body: unknown) => Response | Promise<Response>;
    image?: () => Response;
    queue?: SupportCase[];
  } = {},
) {
  const state = { item };
  const calls = serve((url, request, body) => {
    const last = url.pathname.split("/").at(-1)!;
    if (last === "image") return image();
    if (request.method === "POST") return post(last, body);
    if (last === "cases") return json({ cases: queue, page: 1, size: 2, total: queue.length });
    return json(last === "case-2" ? other : state.item);
  });
  const page = openPage(
    "/support/cases/case-1",
    { "/support/cases/:caseId": <SupportCasePage /> },
    role,
  );
  return { ...page, state, sent: () => calls.filter(([line]) => line.startsWith("POST")) };
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

beforeEach(() => void vi.stubGlobal("WebSocket", Socket));
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("SupportCasePage", () => {
  // 01 AC-1
  it("keeps the messages read-only for compliance", async () => {
    show(waiting, { role: "compliance" });
    expect(await screen.findByText("One line is wrong.")).toBeTruthy();
    expect(screen.getByText(displayDateTime("2026-11-12T10:05:00Z"))).toBeTruthy();
    expect(screen.getByText("Unassigned")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Sri Sai Medicals" })).toBeTruthy();
    expect(screen.queryByRole("button")).toBeNull();
    expect(screen.queryByLabelText("Message")).toBeNull();
  });

  it("lets support staff pick up and reply", async () => {
    const page = show(waiting, {
      post: (action, body) => {
        if (action === "claim") {
          page.state.item = { ...waiting, status: "open", assigneeName: "Nia" };
          return json(page.state.item);
        }
        const sent = { ...message, id: "m2", body: (body as { text: string }).text };
        page.state.item = { ...page.state.item, messages: [message, sent] };
        return json(sent);
      },
    });
    await screen.findByText("One line is wrong.");
    press("Pick up");
    expect(await screen.findByText("You work on this case now.")).toBeTruthy();
    expect(screen.getByText("Nia")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Pick up" })).toBeNull();
    expect(screen.getByRole("button", { name: "Send" })).toHaveProperty("disabled", true);
    fireEvent.change(screen.getByLabelText("Message"), { target: { value: " Looking now " } });
    press("Send");
    expect(await screen.findByText("Looking now", { selector: "p" })).toBeTruthy();
    await waitFor(() =>
      expect((screen.getByLabelText("Message") as HTMLTextAreaElement).value).toBe(""),
    );
  });

  // 04 rule 3
  it("opens the case that waits longest after a case is resolved", async () => {
    const page = show(waiting, {
      post: () => json({ ...waiting, status: "resolved" }),
      queue: [other],
    });
    await screen.findByText("One line is wrong.");
    press("Mark resolved");
    expect(await screen.findByRole("heading", { name: "Late rider" })).toBeTruthy();
    expect(page.address()).toBe("/support/cases/case-2");
    expect(screen.getByRole("status").textContent).toBe(
      "Case TKT-4 is resolved. This is the next one.",
    );
    expect(page.sent()).toEqual([["POST /api/v1/support/cases/case-1/resolve"]]);
  });

  it("keeps the typed message when the server refuses it", async () => {
    show(waiting, { post: () => json({ detail: "Could not update this case" }, 500) });
    fireEvent.change(await screen.findByLabelText("Message"), { target: { value: "hello" } });
    press("Send");
    expect(await screen.findByText("Could not update this case")).toBeTruthy();
    expect((screen.getByLabelText("Message") as HTMLTextAreaElement).value).toBe("hello");
  });

  it("shows a photo, or why it cannot open", async () => {
    const photo = { ...waiting, messages: [{ ...message, authorName: "", hasImage: true }] };
    show(photo);
    expect(await screen.findByText("Opening the photo")).toBeTruthy();
    expect(await screen.findByRole("img", { name: "Photo" })).toBeTruthy();
    expect(screen.getByText("Support")).toBeTruthy();
    cleanup();
    show(photo, { image: () => json({}, 500) });
    expect(await screen.findByText("Could not open the photo")).toBeTruthy();
  });

  it("shows a resolved case of a customer without messages", async () => {
    show({
      ...waiting,
      status: "resolved",
      resolvedAt: "2026-11-13T10:00:00Z",
      pharmacyId: null,
      pharmacyName: "",
      openedByName: "Ria",
      messages: undefined,
    });
    expect(await screen.findByText("No messages.")).toBeTruthy();
    expect(screen.getByText("Ria")).toBeTruthy();
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("shows why it did not load", async () => {
    serve(() => json({ detail: "Case was not found" }, 404));
    openPage("/support/cases/x", { "/support/cases/:caseId": <SupportCasePage /> }, "support");
    expect(await screen.findByText("Case was not found")).toBeTruthy();
    cleanup();
    openPage("/bare", { "/bare": <SupportCasePage /> }, "support");
    expect(screen.getByText("Loading the case")).toBeTruthy();
  });

  it("keeps the case and the text of now when the answer about another case arrives late", async () => {
    const late = held();
    const page = show(waiting, { post: late.ask });
    const type = (value: string) =>
      fireEvent.change(screen.getByLabelText("Message"), { target: { value } });
    await screen.findByText("One line is wrong.");
    type("Looking now");
    press("Send");
    await waitFor(() => expect(page.sent()).toHaveLength(1));
    await page.go("/support/cases/case-2");
    expect(await screen.findByRole("heading", { level: 1, name: "Late rider" })).toBeTruthy();
    type("For the second case");
    await act(async () => {
      late.send(json({ ...message, id: "m2" }));
      await new Promise((resolve) => setTimeout(resolve, 20));
    });
    expect(screen.getByRole("heading", { level: 1, name: "Late rider" })).toBeTruthy();
    expect(screen.getByLabelText("Message")).toHaveProperty("value", "For the second case");
  });
});
