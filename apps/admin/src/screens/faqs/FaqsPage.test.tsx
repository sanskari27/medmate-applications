import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { FaqsPage } from "./FaqsPage";

const first = {
  id: "faq-1",
  question: "Add stock?",
  answer: "Go to Inventory.",
  position: 1,
  published: true,
};
const second = { ...first, id: "faq-2", question: "Export sales?", position: 2, published: false };

function show(
  role = "admin",
  change: (request: Request, body: unknown) => Response = () => json(first),
) {
  const listed = [first, second];
  const calls = serve((_url, request, body) =>
    request.method === "GET" ? json(listed) : change(request, body),
  );
  openPage("/support/faqs", { "/support/faqs": <FaqsPage /> }, role);
  return { listed, sent: () => calls.filter(([line]) => !line.startsWith("GET")) };
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("FaqsPage", () => {
  // 01 AC-1
  it("lets compliance read the FAQs and change nothing", async () => {
    show("compliance");
    expect(await screen.findByText("Export sales?")).toBeTruthy();
    expect(screen.getByText("Published")).toBeTruthy();
    expect(screen.getByText("Hidden")).toBeTruthy();
    expect(screen.queryByRole("switch")).toBeNull();
    expect(screen.queryByRole("button", { name: /Add|Edit|Move/ })).toBeNull();
  });

  it("lets support staff add an FAQ, and keeps the text when the server refuses it", async () => {
    let refused = true;
    const page = show("support", (_request, body) => {
      if (refused) return json({ detail: "The question exists already" }, 409);
      page.listed.push({ ...first, id: "faq-3", ...(body as object) });
      return json(page.listed.at(-1));
    });
    await screen.findByText("Add stock?");
    press("Add FAQ");
    const dialog = within(await screen.findByRole("dialog", { name: "Add FAQ" }));
    const save = dialog.getByRole("button", { name: "Save" }) as HTMLButtonElement;
    expect(save.disabled).toBe(true);
    fireEvent.change(dialog.getByLabelText("Question"), { target: { value: "Can I pause?" } });
    fireEvent.change(dialog.getByLabelText("Answer"), { target: { value: "Yes, in Settings." } });
    fireEvent.click(save);
    expect(await dialog.findByText("The question exists already")).toBeTruthy();
    refused = false;
    fireEvent.click(save);
    expect(await screen.findByText("The FAQ is saved.")).toBeTruthy();
    expect(screen.getByText("Can I pause?")).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("edits, hides and shows an FAQ", async () => {
    const page = show("admin", (request, body) => {
      const at = page.listed.findIndex((row) => request.url.endsWith(row.id));
      page.listed[at] = { ...page.listed[at]!, ...(body as object) };
      return json(page.listed[at]);
    });
    await screen.findByText("Add stock?");
    press("Edit Add stock?");
    fireEvent.click(await screen.findByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    press("Edit Add stock?");
    fireEvent.change(await screen.findByLabelText("Question"), { target: { value: "Add items?" } });
    press("Save");
    expect(await screen.findByText("Add items?")).toBeTruthy();
    fireEvent.click(screen.getByRole("switch", { name: "Hide Add items?" }));
    expect(await screen.findByRole("switch", { name: "Publish Add items?" })).toBeTruthy();
    expect(page.sent().map(([line]) => line)).toEqual([
      "PATCH /api/v1/support/faqs/faq-1",
      "PATCH /api/v1/support/faqs/faq-1",
    ]);
  });

  it("changes the order, but not beyond the ends of the list", async () => {
    const page = show("admin", () => {
      page.listed.reverse();
      return json(page.listed);
    });
    await screen.findByText("Add stock?");
    expect(screen.getByRole("button", { name: "Move up Add stock?" })).toHaveProperty(
      "disabled",
      true,
    );
    press("Move down Add stock?");
    await waitFor(() => expect(page.sent()).toHaveLength(1));
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "Move up Export sales?" })).toHaveProperty(
        "disabled",
        true,
      ),
    );
    press("Move up Add stock?");
    await waitFor(() =>
      expect(page.sent().map(([, body]) => body)).toEqual([
        { ids: ["faq-2", "faq-1"] },
        { ids: ["faq-1", "faq-2"] },
      ]),
    );
  });

  it("shows why it did not load", async () => {
    serve(() => json({ detail: "Could not load support" }, 500));
    openPage("/support/faqs", { "/support/faqs": <FaqsPage /> });
    expect(await screen.findByText("Could not load support")).toBeTruthy();
  });
});
