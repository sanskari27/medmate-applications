import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { ComponentProps } from "react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { Offer } from "@/libs/utils/offersUtils/model";
import { OfferDialog } from "./OfferDialog";

const offer: Offer = {
  id: "OFR-1",
  title: "Monsoon",
  code: "NAMMA25",
  type: "pct",
  value: "10.00",
  scope: "product",
  target: "med-a",
  active: true,
  itemCount: 1,
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderDialog(
  props: Partial<ComponentProps<typeof OfferDialog>> = {},
  fetchImpl?: (url: string) => Response | Promise<Response>,
) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (fetchImpl) return fetchImpl(url);
      return json({ products: [] });
    }),
  );
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <Provider store={createAppStore()}>
      <OfferDialog
        offer={null}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={onSave}
        {...props}
      />
    </Provider>,
  );
  return { onClose, onSave };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("OfferDialog", () => {
  it("explains each missing field, then launches a valid offer", async () => {
    const { onSave, onClose } = renderDialog({ error: "Could not save the offer" });
    expect(screen.getByText("Could not save the offer")).toBeTruthy();
    expect(screen.getByText("Enter a coupon code for this offer.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Launch offer" })).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("NAMMA25"), { target: { value: "save10" } });
    expect(screen.getByText("Enter a title so staff can recognise this offer.")).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("Monsoon Health Sale"), {
      target: { value: "Monsoon" },
    });
    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "101" } });
    expect(
      screen.getAllByText("Percent off cannot be more than 100. Enter 100 or less.").length,
    ).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Discount type"), { target: { value: "flat" } });
    expect(screen.getByText("Amount off (₹)")).toBeTruthy();
    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "x" } });
    expect(screen.getByText("Fill in every required field before saving.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Discount type"), { target: { value: "pct" } });
    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Applies to"), { target: { value: "product" } });
    expect(screen.getByText("Choose which product this offer applies to.")).toBeTruthy();
    const dialog = screen.getByRole("dialog", { name: "Create offer" });
    fireEvent.click(dialog);
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(dialog.parentElement as HTMLElement);
    expect(onClose).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole("button", { name: "Launch offer" }));
    expect(onSave).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Applies to"), { target: { value: "all" } });
    fireEvent.click(screen.getByRole("button", { name: "Launch offer" }));
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining({ code: "SAVE10", title: "Monsoon", type: "pct", scope: "all" }),
    );
  });

  it("searches inventory, keeps a missing target, and saves an edit", async () => {
    const resolvers: Array<(response: Response) => void> = [];
    const { onSave } = renderDialog(
      { offer, saving: false, error: null },
      () =>
        new Promise((resolve) => {
          resolvers.push(resolve);
        }),
    );
    expect(screen.getByRole("dialog", { name: "Edit offer" })).toBeTruthy();
    expect(screen.getByRole("option", { name: "med-a" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "cr" } });
    await waitFor(() => expect(resolvers.length).toBe(1));
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "crocin" } });
    resolvers[0](
      json({
        products: [{ productId: "other", name: "Other" }],
      }),
    );
    await waitFor(() => expect(resolvers.length).toBe(2));
    resolvers[1](
      json({
        products: [
          {
            productId: "med-a",
            name: "Crocin Advance",
            marketer: null,
            composition: null,
            form: null,
            pack: null,
            type: null,
            reorderLevel: 1,
            rack: null,
            rackAlt: null,
            batches: [],
          },
        ],
      }),
    );
    expect(await screen.findByRole("option", { name: "Crocin Advance" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Product"), { target: { value: "med-a" } });
    fireEvent.click(screen.getByRole("button", { name: "Save offer" }));
    expect(onSave).toHaveBeenCalledWith(expect.objectContaining({ target: "med-a" }));
  });

  it("clears products when the search fails and hides the hint while saving", async () => {
    const pending: Array<(response: Response) => void> = [];
    const { onClose } = renderDialog(
      { saving: true, error: null },
      () =>
        new Promise((resolve) => {
          pending.push(resolve);
        }),
    );
    expect(screen.queryByText("Enter a coupon code for this offer.")).toBeNull();
    expect(
      (screen.getByRole("button", { name: "Launch offer" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Applies to"), { target: { value: "product" } });
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "crocin" } });
    await waitFor(() => expect(pending.length).toBe(1));
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "" } });
    await new Promise((resolve) => setTimeout(resolve, 350));
    await act(async () => {
      pending[0](
        json({
          products: [
            {
              productId: "med-a",
              name: "Crocin",
              marketer: null,
              composition: null,
              form: null,
              pack: null,
              type: null,
              reorderLevel: 1,
              rack: null,
              rackAlt: null,
              batches: [],
            },
          ],
        }),
      );
    });
    expect(screen.queryByRole("option", { name: "Crocin" })).toBeNull();

    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "drop" } });
    await waitFor(() => expect(pending.length).toBe(2));
    await act(async () => {
      pending[1](json({ detail: "down" }, 500));
    });
    await waitFor(() => expect(screen.getByLabelText("Product")).toBeTruthy());

    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "zzz" } });
    await waitFor(() => expect(pending.length).toBe(3));
    fireEvent.change(screen.getByLabelText("Search product"), { target: { value: "" } });
    await new Promise((resolve) => setTimeout(resolve, 350));
    await act(async () => {
      pending[2](json({ detail: "down" }, 500));
    });
    await waitFor(() => expect(screen.queryByRole("option", { name: "Crocin" })).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalled();
  });
});
