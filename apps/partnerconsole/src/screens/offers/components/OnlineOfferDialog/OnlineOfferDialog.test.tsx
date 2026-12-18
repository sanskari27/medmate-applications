import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { ComponentProps } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { OnlineOffer } from "@/libs/utils/offersUtils/online";
import { OnlineOfferDialog } from "./OnlineOfferDialog";

const offer: OnlineOffer = {
  id: "coupon-1",
  code: "STORE10",
  title: "Store welcome",
  discountType: "pct",
  discountValue: "10.00",
  maxDiscount: "50.00",
  minOrder: "100.00",
  startsAt: "2026-01-01T00:00:00.000Z",
  endsAt: "2026-02-01T00:00:00.000Z",
  maxRedemptions: 20,
  maxPerCustomer: 1,
  active: true,
  redemptions: 0,
  banner: { contentType: "image/png", url: "https://files.example/banner.png" },
};

function banner(type = "image/png") {
  return new File(["img"], "banner.png", { type });
}

function submit() {
  fireEvent.submit(document.querySelector("form") as HTMLFormElement);
}

function forceValue(label: string, raw: string) {
  const input = screen.getByLabelText(label);
  Object.defineProperty(input, "value", { configurable: true, get: () => raw, set() {} });
  fireEvent.change(input);
  Reflect.deleteProperty(input, "value");
}

function renderDialog(props: Partial<ComponentProps<typeof OnlineOfferDialog>> = {}) {
  const onClose = vi.fn();
  const onSave = vi.fn();
  const view = render(
    <OnlineOfferDialog
      offer={null}
      saving={false}
      error={null}
      onClose={onClose}
      onSave={onSave}
      {...props}
    />,
  );
  return { onClose, onSave, ...view };
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("OnlineOfferDialog", () => {
  it("reports each validation error, then creates a coupon", () => {
    URL.createObjectURL = vi.fn(() => "blob:banner");
    URL.revokeObjectURL = vi.fn();
    const focus = vi.spyOn(HTMLElement.prototype, "focus");
    const { onSave, onClose, unmount } = renderDialog({ error: "Saved badly" });
    expect(screen.getByRole("alert").textContent).toBe("Saved badly");
    expect(screen.getByRole("button", { name: "Create coupon" })).toBeTruthy();
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a coupon code customers can type at checkout.",
    );
    fireEvent.change(screen.getByLabelText("Coupon code"), { target: { value: "ab" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Use 4–20 letters, numbers, or hyphens in the coupon code.",
    );
    fireEvent.change(screen.getByLabelText("Coupon code"), { target: { value: "save10" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a title so customers can recognise this offer.",
    );
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "a".repeat(81) } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Shorten the title to 80 characters or fewer.",
    );
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "Welcome" } });
    fireEvent.change(screen.getByLabelText("Percent off"), { target: { value: "" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe("Enter a discount greater than zero.");
    fireEvent.change(screen.getByLabelText("Percent off"), { target: { value: "101" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Percent off cannot be more than 100. Enter 100 or less.",
    );
    fireEvent.change(screen.getByLabelText("Percent off"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Maximum discount (₹)"), { target: { value: "0" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a maximum rupee discount greater than zero, or leave it blank.",
    );
    fireEvent.change(screen.getByLabelText("Maximum discount (₹)"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Minimum order (₹)"), { target: { value: "-1" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a minimum order amount greater than zero, or leave it blank.",
    );
    fireEvent.change(screen.getByLabelText("Minimum order (₹)"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Use limit"), { target: { value: "0" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a whole number for how many times this coupon can be used, or leave it blank.",
    );
    fireEvent.change(screen.getByLabelText("Use limit"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Per customer"), { target: { value: "1.5" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a whole number for uses per customer, or leave it blank.",
    );
    fireEvent.change(screen.getByLabelText("Per customer"), { target: { value: "" } });
    forceValue("Starts", "not-a-date");
    submit();
    expect(screen.getByRole("alert").textContent).toBe("Enter a valid start date and time.");
    fireEvent.change(screen.getByLabelText("Starts"), { target: { value: "2026-02-02T10:00" } });
    forceValue("Ends", "not-a-date");
    submit();
    expect(screen.getByRole("alert").textContent).toBe("Enter a valid end date and time.");
    fireEvent.change(screen.getByLabelText("Ends"), { target: { value: "2026-01-01T10:00" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe("End the offer after it starts.");
    fireEvent.change(screen.getByLabelText("Starts"), { target: { value: "" } });
    fireEvent.change(screen.getByLabelText("Ends"), { target: { value: "" } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe("Add a banner image for this online offer.");
    const input = document.getElementById("online-banner") as HTMLInputElement;
    fireEvent.change(input, { target: { files: [] } });
    fireEvent.change(input, { target: { files: [banner("text/plain")] } });
    submit();
    expect(screen.getByRole("alert").textContent).toBe(
      "Use a JPEG, PNG, or WebP file for the banner.",
    );
    fireEvent.click(screen.getByRole("radio", { name: "Flat amount" }));
    expect(screen.queryByLabelText("Maximum discount (₹)")).toBeNull();
    fireEvent.change(screen.getByLabelText("Amount off (₹)"), { target: { value: "25" } });
    fireEvent.click(screen.getByRole("radio", { name: "Percent" }));
    fireEvent.change(input, { target: { files: [banner()] } });
    expect(document.querySelector("img")?.getAttribute("src")).toBe("blob:banner");
    fireEvent.click(screen.getByRole("checkbox", { name: "Active" }));
    const lookup = vi.spyOn(document, "getElementById").mockReturnValue(null);
    fireEvent.change(screen.getByLabelText("Coupon code"), { target: { value: "" } });
    submit();
    lookup.mockRestore();
    fireEvent.change(screen.getByLabelText("Coupon code"), { target: { value: "save10" } });
    submit();
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining({
        code: "SAVE10",
        title: "Welcome",
        active: false,
        discountType: "pct",
      }),
    );
    expect(focus).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    screen
      .getByRole("dialog")
      .dispatchEvent(new Event("cancel", { bubbles: true, cancelable: true }));
    expect(onClose).toHaveBeenCalled();
    unmount();
    expect(URL.revokeObjectURL).toHaveBeenCalled();
  });

  it("edits a coupon without replacing the banner", () => {
    const saving = renderDialog({ offer, saving: true });
    expect(screen.getByRole("heading", { name: "Edit coupon" })).toBeTruthy();
    expect(screen.getByText("Replace banner")).toBeTruthy();
    expect(saving.container.querySelector("img")?.getAttribute("src")).toBe(offer.banner.url);
    expect(
      (screen.getByRole("button", { name: "Save coupon" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    saving.unmount();
    const view = renderDialog({ offer: { ...offer, discountType: "flat" }, saving: false });
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "Edited" } });
    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    expect(view.onSave).toHaveBeenCalled();
  });

  it("opens with showModal and closes the dialog afterwards", () => {
    const proto = HTMLDialogElement.prototype;
    const show = proto.showModal;
    const close = proto.close;
    const openDesc = Object.getOwnPropertyDescriptor(proto, "open");
    let opened = false;
    const closeFn = vi.fn();
    Object.defineProperty(proto, "open", { configurable: true, get: () => opened });
    Object.defineProperty(proto, "showModal", {
      configurable: true,
      value() {
        opened = true;
      },
    });
    Object.defineProperty(proto, "close", { configurable: true, value: closeFn });
    const view = renderDialog();
    expect(opened).toBe(true);
    view.unmount();
    expect(closeFn).toHaveBeenCalled();
    if (openDesc) Object.defineProperty(proto, "open", openDesc);
    Object.defineProperty(proto, "showModal", { configurable: true, value: show });
    Object.defineProperty(proto, "close", { configurable: true, value: close });
  });

  it("skips a preview when object URLs are unavailable and when the dialog is already open", () => {
    const create = URL.createObjectURL;
    const revoke = URL.revokeObjectURL;
    Object.defineProperty(URL, "createObjectURL", { configurable: true, value: undefined });
    const { unmount } = renderDialog();
    fireEvent.change(document.getElementById("online-banner") as HTMLInputElement, {
      target: { files: [banner()] },
    });
    expect(screen.queryByRole("img")).toBeNull();
    unmount();
    Object.defineProperty(URL, "createObjectURL", { configurable: true, value: create });
    Object.defineProperty(URL, "revokeObjectURL", { configurable: true, value: revoke });

    const proto = HTMLDialogElement.prototype;
    const show = proto.showModal;
    const close = proto.close;
    Object.defineProperty(proto, "showModal", { configurable: true, value: undefined });
    Object.defineProperty(proto, "close", { configurable: true, value: undefined });
    const missing = renderDialog();
    expect(missing.container.querySelector("dialog")?.hasAttribute("open")).toBe(true);
    missing.unmount();
    Object.defineProperty(proto, "showModal", { configurable: true, value: show });
    Object.defineProperty(proto, "close", { configurable: true, value: close });

    const open = Object.getOwnPropertyDescriptor(proto, "open");
    Object.defineProperty(proto, "open", { configurable: true, get: () => true });
    const showModal = vi.fn();
    Object.defineProperty(proto, "showModal", { configurable: true, value: showModal });
    const already = renderDialog();
    expect(showModal).not.toHaveBeenCalled();
    already.unmount();
    if (open) Object.defineProperty(proto, "open", open);
    Object.defineProperty(proto, "showModal", { configurable: true, value: show });
  });
});
