import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PrescriptionDetail } from "@/libs/types/prescriptions";
import { file, json, openPage, serve } from "../../../test-page";
import { PrescriptionDetailPage } from "./PrescriptionDetailPage";

const pending: PrescriptionDetail = {
  id: "rx-1",
  customerPhone: "+919811111111",
  fileName: "rx.pdf",
  contentType: "application/pdf",
  status: "pending",
  createdAt: "2026-11-20T10:00:00Z",
  reviewedAt: null,
  accountId: "customer-1",
  rejectionReason: null,
  lines: [],
};
const second = { ...pending, id: "rx-2", customerPhone: "+919822222222" };

function show(
  upload: PrescriptionDetail,
  decide: () => Response = () => json(upload),
  waiting: PrescriptionDetail[] = [],
) {
  const calls = serve((url, request) => {
    if (url.pathname.includes("/file")) return file("application/pdf");
    if (request.method === "POST") return decide();
    if (url.search) return json({ uploads: waiting, page: 1, size: 2, total: waiting.length });
    return json(url.pathname.endsWith("rx-2") ? second : upload);
  });
  const page = openPage(
    "/prescriptions/rx-1",
    {
      "/prescriptions/:prescriptionId": <PrescriptionDetailPage />,
      "/bare": <PrescriptionDetailPage />,
    },
    "pharmacist",
  );
  const sent = () => calls.filter(([line]) => line.startsWith("POST"));
  return { ...page, calls, sent };
}

const change = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const approve = () => screen.getByRole("button", { name: "Approve" }) as HTMLButtonElement;

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("PrescriptionDetailPage", () => {
  it("waits without an id, and shows why it could not load", async () => {
    const calls = serve(() => json({ detail: "Prescription was not found" }, 404));
    openPage("/bare", { "/bare": <PrescriptionDetailPage /> }, "pharmacist");
    expect(screen.getByText("Loading prescription")).toBeTruthy();
    cleanup();
    openPage(
      "/prescriptions/rx-1",
      { "/prescriptions/:prescriptionId": <PrescriptionDetailPage /> },
      "pharmacist",
    );
    expect(await screen.findByText("Prescription was not found")).toBeTruthy();
    expect(calls.at(-1)).toEqual(["GET /api/v1/prescription-uploads/rx-1"]);
  });

  it("checks the medicines and approves each one with the doctor's name", async () => {
    const page = show(pending, () => json({ detail: "Stop here" }, 400));
    expect(await screen.findByRole("heading", { name: /\+919811111111/ })).toBeTruthy();
    expect(await screen.findByTitle("rx.pdf")).toBeTruthy();
    expect(approve().disabled).toBe(true);
    change("Product id", "DR1");
    change("Expiry", "2026-12-31");
    change("Doctor on the prescription", "  Dr Rao ");
    for (const wrong of ["0", "x", "100"]) {
      change("Quantity", wrong);
      expect(approve().disabled).toBe(true);
    }
    change("Quantity", "1");
    expect(approve().disabled).toBe(false);
    fireEvent.click(screen.getByRole("button", { name: "Add another medicine" }));
    fireEvent.click(screen.getByRole("button", { name: "Add another medicine" }));
    expect(approve().disabled).toBe(true);
    change("Product id 2", " DR2 ");
    change("Quantity 2", "3");
    fireEvent.click(screen.getByRole("button", { name: "Remove medicine 3" }));
    // Enter, which a barcode scanner also sends, submits the form of a field. There is none.
    for (const field of screen.getAllByRole<HTMLInputElement>("textbox")) {
      expect(field.form).toBeNull();
    }
    fireEvent.click(approve());
    expect(await screen.findByText("Stop here")).toBeTruthy();
    expect(page.sent()).toEqual([
      [
        "POST /api/v1/prescription-uploads/rx-1/decision",
        {
          decision: "approve",
          expiresOn: "2026-12-31",
          prescribedBy: "Dr Rao",
          lines: [
            { productId: "DR1", qty: 1 },
            { productId: "DR2", qty: 3 },
          ],
        },
      ],
    ]);
  });

  // 04 rule 3
  it("opens the next oldest upload after a decision, and the list when none is left", async () => {
    const waiting = [pending, second];
    const approved = { ...pending, status: "approved" as const };
    const page = show(pending, () => json(approved), waiting);
    const fill = () => {
      change("Product id", "DR1");
      change("Expiry", "2026-12-31");
      change("Doctor on the prescription", "Dr Rao");
      fireEvent.click(approve());
    };
    await screen.findByLabelText("Product id");
    fill();
    expect(await screen.findByRole("heading", { name: /\+919822222222/ })).toBeTruthy();
    expect(screen.getByRole("status").textContent).toBe(
      "The prescription of +919811111111 is approved. This is the next one.",
    );
    expect((screen.getByLabelText("Product id") as HTMLInputElement).value).toBe("");
    waiting.splice(0, 1);
    fill();
    await waitFor(() => expect(page.address()).toBe("/prescriptions"));
  });

  it("rejects with a reason that the customer reads", async () => {
    let refused = true;
    const rejected = { ...pending, status: "rejected" as const };
    const page = show(pending, () =>
      refused ? json({ detail: "Could not reject this prescription" }, 500) : json(rejected),
    );
    fireEvent.click(await screen.findByRole("button", { name: "Reject" }));
    const dialog = within(await screen.findByRole("dialog", { name: "Reject this prescription?" }));
    fireEvent.change(dialog.getByLabelText("Rejection reason"), { target: { value: "Blurry" } });
    const confirm = dialog.getByRole("button", { name: "Reject prescription" });
    fireEvent.click(confirm);
    expect(await dialog.findByText("Could not reject this prescription")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    refused = false;
    fireEvent.click(screen.getByRole("button", { name: "Reject" }));
    fireEvent.change(await screen.findByLabelText("Rejection reason"), {
      target: { value: "Blurry" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject prescription" }));
    await waitFor(() => expect(page.address()).toBe("/prescriptions"));
    expect(page.sent()[1]![1]).toEqual({ decision: "reject", reason: "Blurry" });
  });

  it("shows a finished prescription without a decision", async () => {
    show({
      ...pending,
      status: "rejected",
      rejectionReason: "Blurry",
      lines: [{ productId: "DR1", name: "Crocin", qty: 2 }],
      pages: [
        { index: 0, fileName: "rx.pdf", contentType: "application/pdf" },
        { index: 1, fileName: "page.jpg", contentType: "image/jpeg" },
      ],
    });
    expect(await screen.findByText("Rejected: Blurry")).toBeTruthy();
    expect(screen.getByRole("rowheader", { name: "Crocin" })).toBeTruthy();
    expect(await screen.findByTitle("rx.pdf")).toBeTruthy();
    expect(await screen.findByRole("img", { name: "page.jpg" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Approve|Reject/ })).toBeNull();
  });
});
