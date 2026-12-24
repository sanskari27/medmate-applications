import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState, type ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { applyPatch, emptyDraft } from "@/screens/setup/model/draft";
import type { DraftPatch, SetupDraft } from "@/libs/utils/setupUtils/types";
import {
  BusinessStep,
  FeaturesStep,
  InvoiceStep,
  LocationStep,
  PharmacistStep,
  PinStep,
  ReviewStep,
  TaxStep,
  WelcomeStep,
} from "./steps";

function Harness({
  initial,
  children,
}: {
  initial?: SetupDraft;
  children: (draft: SetupDraft, onChange: (patch: DraftPatch) => void) => ReactNode;
}) {
  const [draft, setDraft] = useState(initial ?? emptyDraft());
  return (
    <>
      {children(draft, (patch) => setDraft((current) => applyPatch(current, patch)))}
      <output aria-label="draft-name">{draft.name}</output>
    </>
  );
}

function postPin(latitude = 13.1, longitude = 77.2) {
  const frame = screen.getByTitle("Pharmacy location map") as HTMLIFrameElement;
  const event = new MessageEvent("message", {
    origin: window.location.origin,
    data: {
      type: "medmate-pharmacy-pin",
      latitude,
      longitude,
      address: "12 Market Road",
      city: "Bengaluru",
      state: "Karnataka",
      pincode: "560001",
    },
  });
  Object.defineProperty(event, "source", { configurable: true, value: frame.contentWindow });
  window.dispatchEvent(event);
}

function file(name: string, type: string) {
  return new File(["x"], name, { type });
}

describe("setup steps", () => {
  afterEach(() => {
    cleanup();
  });
  it("shows the welcome points", () => {
    render(<WelcomeStep />);
    expect(screen.getByText("GST billing & invoices")).toBeTruthy();
    expect(screen.getByText("Inventory, batches & expiry")).toBeTruthy();
    expect(screen.getByText("Online store & orders")).toBeTruthy();
    expect(screen.getByText("Reports, GST & CA sharing")).toBeTruthy();
  });

  it("edits the business profile, including removing a type", () => {
    render(
      <Harness>
        {(draft, onChange) => <BusinessStep draft={draft} phone="9886012345" onChange={onChange} />}
      </Harness>,
    );
    fireEvent.change(screen.getByPlaceholderText("e.g. Sri Sai Medicals"), {
      target: { value: "Care" },
    });
    fireEvent.change(screen.getByPlaceholderText("Your neighbourhood pharmacy"), {
      target: { value: "Open late" },
    });
    const retail = screen.getByRole("button", { name: "Retail Pharmacy" });
    fireEvent.click(retail);
    expect(retail.getAttribute("aria-pressed")).toBe("true");
    fireEvent.click(retail);
    expect(retail.getAttribute("aria-pressed")).toBe("false");
    const selects = screen.getAllByRole("combobox");
    fireEvent.change(selects[0], { target: { value: "pharmacy" } });
    fireEvent.change(selects[1], { target: { value: "Proprietorship" } });
    fireEvent.change(selects[2], { target: { value: "Pharmacy & Healthcare" } });
    fireEvent.change(screen.getByPlaceholderText("store@email.com"), {
      target: { value: "a@b.co" },
    });
    expect((screen.getByDisplayValue("+91 98860 12345") as HTMLInputElement).readOnly).toBe(true);
    fireEvent.click(screen.getByRole("switch", { name: "Monday open" }));
    const logo = new File(["a"], "logo.png", { type: "image/png" });
    fireEvent.change(document.querySelector('input[type="file"]') as HTMLInputElement, {
      target: { files: [logo] },
    });
    expect(screen.getByLabelText("draft-name").textContent).toBe("Care");
  });

  it("stores a map pin and address fields", () => {
    const onChange = vi.fn();
    render(<PinStep draft={emptyDraft()} phone="" onChange={onChange} />);
    postPin();
    expect(onChange).toHaveBeenCalledWith(
      expect.objectContaining({ latitude: 13.1, longitude: 77.2, city: "Bengaluru" }),
    );
    render(
      <Harness>
        {(draft, change) => <LocationStep draft={draft} phone="" onChange={change} />}
      </Harness>,
    );
    fireEvent.change(document.querySelector("textarea") as HTMLTextAreaElement, {
      target: { value: "12 Road" },
    });
    const inputs = screen.getAllByRole("textbox");
    fireEvent.change(inputs[1], { target: { value: "Bengaluru" } });
    fireEvent.change(inputs[2], { target: { value: "560001" } });
    fireEvent.change(screen.getByRole("combobox"), { target: { value: "Karnataka" } });
    expect((inputs[1] as HTMLInputElement).value).toBe("Bengaluru");
  });

  it("uppercases tax ids, attaches each licence, and toggles TDS and TCS", () => {
    render(
      <Harness>
        {(draft, onChange) => <TaxStep draft={draft} phone="" onChange={onChange} />}
      </Harness>,
    );
    const boxes = screen.getAllByRole("textbox");
    fireEvent.change(boxes[0], { target: { value: "ab" } });
    expect((boxes[0] as HTMLInputElement).value).toBe("AB");
    fireEvent.change(boxes[1], { target: { value: "pan" } });
    fireEvent.change(boxes[2], { target: { value: "dl-1" } });
    fireEvent.change(boxes[3], { target: { value: "fs-1" } });
    fireEvent.change(boxes[4], { target: { value: "tl-1" } });
    const inputs = document.querySelectorAll('input[type="file"]');
    const names = ["gst.pdf", "pan.png", "drug.png", "fssai.png", "trade.png"];
    inputs.forEach((input, index) => {
      fireEvent.change(input, {
        target: { files: [file(names[index], index === 0 ? "application/pdf" : "image/png")] },
      });
    });
    expect(screen.getByText("gst.pdf")).toBeTruthy();
    fireEvent.click(screen.getByRole("switch", { name: "Enable TDS" }));
    fireEvent.click(screen.getByRole("switch", { name: "Enable TCS" }));
    expect(screen.getByRole("switch", { name: "Enable TDS" }).getAttribute("aria-checked")).toBe(
      "true",
    );
  });

  it("records the pharmacist and invoice fields", () => {
    render(
      <Harness>
        {(draft, onChange) => (
          <>
            <PharmacistStep draft={draft} phone="" onChange={onChange} />
            <InvoiceStep draft={draft} phone="" onChange={onChange} />
          </>
        )}
      </Harness>,
    );
    fireEvent.change(screen.getByPlaceholderText("Name, B.Pharm (Reg. No.)"), {
      target: { value: "Asha" },
    });
    const files = document.querySelectorAll('input[type="file"]');
    fireEvent.change(files[0], {
      target: { files: [file("cert.pdf", "application/pdf")] },
    });
    fireEvent.change(files[1], {
      target: { files: [file("sign.png", "image/png")] },
    });
    const boxes = screen.getAllByRole("textbox");
    fireEvent.change(boxes[1], { target: { value: "CARE" } });
    fireEvent.change(document.querySelectorAll("textarea")[0], { target: { value: "Pay now" } });
    expect(screen.getByText("cert.pdf")).toBeTruthy();
    expect(screen.getByText("sign.png")).toBeTruthy();
  });

  it("toggles each feature", () => {
    render(
      <Harness>
        {(draft, onChange) => <FeaturesStep draft={draft} phone="" onChange={onChange} />}
      </Harness>,
    );
    for (const name of [
      "Accept online orders",
      "Self-order kiosk",
      "e-Invoicing",
      "Loose / per-tablet selling",
    ]) {
      fireEvent.click(screen.getByRole("switch", { name }));
      expect(screen.getByRole("switch", { name }).getAttribute("aria-checked")).toBe("true");
    }
    expect(screen.getByText("On")).toBeTruthy();
  });

  it("reviews an empty pharmacy and a documented hospital", () => {
    const { rerender } = render(
      <ReviewStep draft={emptyDraft()} phone="" onChange={() => undefined} />,
    );
    expect(screen.getByRole("heading", { name: "Your pharmacy" })).toBeTruthy();
    expect(screen.getAllByText("Pharmacy").length).toBeGreaterThan(0);
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Off").length).toBe(3);

    const full = {
      ...emptyDraft(),
      pharmacyType: "hospital" as const,
      name: "City Hospital",
      businessTypes: ["Hospital Pharmacy", "Retail Pharmacy"],
      city: "Bengaluru",
      state: "Karnataka",
      latitude: 13.1,
      longitude: 77.2,
      gstin: "29ABCDE1234F1Z5",
      pan: "ABCDE1234F",
      drugLicenceNo: "DL",
      fssaiNo: "FS",
      tradeLicenceNo: "TL",
      invoicePrefix: "CITY",
      pharmacistName: "Asha Rao, B.Pharm",
      acceptOnlineOrders: true,
      selfOrderKiosk: true,
      looseSelling: true,
      files: {
        gst: file("gst.pdf", "application/pdf"),
        pan: file("pan.png", "image/png"),
        "drug-licence": file("drug.png", "image/png"),
        fssai: file("fssai.png", "image/png"),
        "trade-licence": file("trade.png", "image/png"),
        "pharmacist-certificate": file("cert.pdf", "application/pdf"),
        signature: file("sign.png", "image/png"),
      },
    };
    rerender(<ReviewStep draft={full} phone="" onChange={() => undefined} />);
    expect(screen.getByRole("heading", { name: "City Hospital" })).toBeTruthy();
    expect(screen.getByText(/Hospital Pharmacy, Retail Pharmacy/)).toBeTruthy();
    expect(screen.getByText("13.1, 77.2")).toBeTruthy();
    expect(screen.getByText("29ABCDE1234F1Z5 · attached")).toBeTruthy();
    expect(screen.getByText("Asha Rao")).toBeTruthy();
    expect(screen.getAllByText("Attached").length).toBe(2);
    expect(screen.getAllByText("On").length).toBe(3);
    expect(screen.getAllByText("Hospital").length).toBeGreaterThan(0);
  });
});
