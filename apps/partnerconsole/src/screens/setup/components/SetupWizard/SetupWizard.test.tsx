import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { applicationForm, draftFromApplication } from "@/screens/setup/model/draft";
import type { PharmacyApplication, SetupDraft } from "@/libs/utils/setupUtils/types";
import { SetupWizard } from "./SetupWizard";

const flags = vi.hoisted(() => ({ blockOnFinish: false }));

function invokeClick(element: HTMLElement) {
  const key = Object.keys(element).find((name) => name.startsWith("__reactProps$"));
  const props = key
    ? (element as unknown as Record<string, { onClick?: () => void }>)[key]
    : undefined;
  props?.onClick?.();
}

vi.mock("../steps", async () => {
  const React = await import("react");
  const actual = await vi.importActual<typeof import("../steps")>("../steps");
  return {
    ...actual,
    ReviewStep(props: {
      draft: { name: string };
      phone: string;
      onChange: (patch: { name: string }) => void;
    }) {
      const once = React.useRef(false);
      React.useEffect(() => {
        if (once.current) return;
        once.current = true;
        props.onChange({ name: props.draft.name });
      }, [props]);
      return React.createElement(actual.ReviewStep, props as never);
    },
  };
});

vi.mock("@/screens/setup/model/setupValidation", async () => {
  const actual = await vi.importActual<typeof import("@/screens/setup/model/setupValidation")>(
    "@/screens/setup/model/setupValidation",
  );
  return {
    ...actual,
    stepIssue(draft: SetupDraft, step: number) {
      if (flags.blockOnFinish) return "Pharmacy name is required";
      return actual.stepIssue(draft, step);
    },
  };
});

const application: PharmacyApplication = {
  pharmacyId: "pharmacy-id",
  status: "rejected",
  rejection: { stage: "compliance", comment: "Missing seal" },
  phone: "+919876543210",
  name: "Care Pharmacy",
  tagline: "Open late",
  email: "owner@example.com",
  address: "12 Market Road",
  city: "Bengaluru",
  state: "Karnataka",
  pincode: "560001",
  latitude: 12.9716,
  longitude: 77.5946,
  businessTypes: ["Retail Pharmacy"],
  industry: "Pharmacy & Healthcare",
  registrationType: "Proprietorship",
  pharmacyType: "pharmacy",
  gstin: "29ABCDE1234F1Z5",
  pan: "ABCDE1234F",
  drugLicenceNo: "DL-1",
  fssaiNo: "FSSAI-1",
  tradeLicenceNo: "TL-1",
  enableTds: false,
  enableTcs: false,
  pharmacistName: "Asha Rao",
  invoicePrefix: "CARE",
  terms: "Goods once sold",
  acceptOnlineOrders: true,
  selfOrderKiosk: false,
  eInvoicing: false,
  looseSelling: true,
  lowStockAlerts: true,
  submittedAt: "2026-11-11T10:00:00Z",
  documents: [
    { slot: "logo", contentType: "image/png", url: "/logo" },
    { slot: "gst", contentType: "application/pdf", url: "/gst" },
    { slot: "pan", contentType: "image/png", url: "/pan" },
    { slot: "drug-licence", contentType: "image/png", url: "/drug" },
    { slot: "fssai", contentType: "image/png", url: "/fssai" },
    { slot: "trade-licence", contentType: "image/png", url: "/trade" },
    { slot: "pharmacist-certificate", contentType: "application/pdf", url: "/pharmacist" },
    { slot: "signature", contentType: "image/png", url: "/signature" },
  ],
};

describe("SetupWizard", () => {
  afterEach(() => {
    cleanup();
    flags.blockOnFinish = false;
  });
  it("shows the rejection comment and omits a stored document from the submit", async () => {
    const onSubmit = vi.fn(async (body: FormData) => {
      expect(body.get("pharmacyType")).toBe("pharmacy");
      expect(body.get("gstCertificate")).toBeNull();
      expect(body.get("name")).toBe("Care Pharmacy");
      expect(body.get("latitude")).toBe("12.9716");
      expect(body.get("longitude")).toBe("77.5946");
      expect(body.get("openingHours")).toBeNull();
      return null;
    });
    render(
      <SetupWizard
        phone="+919876543210"
        application={application}
        onSubmit={onSubmit}
        onSignOut={() => undefined}
      />,
    );

    expect(screen.getByText("Missing seal")).toBeTruthy();
    expect(screen.getByText("Compliance rejected this application")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    expect((screen.getByRole("option", { name: "Hospital" }) as HTMLOptionElement).disabled).toBe(
      true,
    );
    expect((screen.getByRole("option", { name: "Pharmacy" }) as HTMLOptionElement).disabled).toBe(
      false,
    );
    for (let step = 0; step < 7; step += 1) {
      fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    }
    fireEvent.click(screen.getByRole("button", { name: "Finish setup" }));
    const confirm = screen.getAllByRole("button", { name: "Finish setup" });
    fireEvent.click(confirm[confirm.length - 1]);

    expect(onSubmit).toHaveBeenCalledOnce();
    expect(applicationForm(draftFromApplication(application)).get("gstCertificate")).toBeNull();
  });

  it("edits every step, rejects a blank continue, and reports admin rejection", async () => {
    const onSubmit = vi.fn(async () => "nope");
    const onSignOut = vi.fn();
    render(
      <SetupWizard
        phone="+919876543210"
        application={{ ...application, rejection: { stage: "admin", comment: "No seal" } }}
        onSubmit={onSubmit}
        onSignOut={onSignOut}
      />,
    );
    expect(screen.getByText("Admin rejected this application")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Back" }));
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.change(screen.getByDisplayValue("Care Pharmacy"), { target: { value: "Care Plus" } });
    fireEvent.click(screen.getByRole("button", { name: "Online Pharmacy" }));
    fireEvent.click(screen.getByRole("switch", { name: "Monday open" }));
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));

    const frame = screen.getByTitle("Pharmacy location map") as HTMLIFrameElement;
    const event = new MessageEvent("message", {
      origin: window.location.origin,
      data: {
        type: "medmate-pharmacy-pin",
        latitude: 13.1,
        longitude: 77.2,
        city: "Mysuru",
        state: "Karnataka",
        pincode: "570001",
      },
    });
    Object.defineProperty(event, "source", { configurable: true, value: frame.contentWindow });
    window.dispatchEvent(event);
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(screen.getByDisplayValue("Bengaluru"), { target: { value: "Mysuru" } });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(screen.getByDisplayValue("29ABCDE1234F1Z5"), {
      target: { value: "29ABCDE1234F1Z5" },
    });
    fireEvent.click(screen.getByRole("switch", { name: "Enable TDS" }));
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(screen.getByDisplayValue("Asha Rao"), { target: { value: "Asha N Rao" } });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.change(screen.getByDisplayValue("CARE"), { target: { value: "MED" } });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.click(screen.getByRole("switch", { name: "Accept online orders" }));
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByText("13.1, 77.2")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Back" }));
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    fireEvent.click(screen.getByRole("button", { name: "Finish setup" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Finish setup" }));
    fireEvent.click(screen.getAllByRole("button", { name: "Finish setup" })[1]);
    expect(await screen.findByText("nope")).toBeTruthy();
  });

  it("stops on the first invalid step and ignores a second finish while saving", async () => {
    const blank = {
      ...application,
      rejection: null,
      name: "",
      pharmacyType: "",
      email: "",
      registrationType: "",
      industry: "",
    } as unknown as PharmacyApplication;
    render(
      <SetupWizard
        phone="+919876543210"
        application={blank}
        onSubmit={async () => null}
        onSignOut={() => undefined}
      />,
    );
    expect(screen.queryByText(/rejected this application/)).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Get started" }));
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));
    expect(
      screen.getByText("Choose whether this is a pharmacy or a hospital pharmacy."),
    ).toBeTruthy();

    let release: (value: string | null) => void = () => undefined;
    const onSubmit = vi.fn(
      () =>
        new Promise<string | null>((resolve) => {
          release = resolve;
        }),
    );
    render(
      <SetupWizard
        phone="+919876543210"
        application={application}
        onSubmit={onSubmit}
        onSignOut={() => undefined}
      />,
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Get started" }).at(-1) as HTMLElement);
    for (let step = 0; step < 7; step += 1) {
      fireEvent.click(screen.getAllByRole("button", { name: "Continue" }).at(-1) as HTMLElement);
    }
    fireEvent.click(screen.getAllByRole("button", { name: "Finish setup" }).at(-1) as HTMLElement);
    const finish = screen.getAllByRole("button", { name: "Finish setup" });
    fireEvent.click(finish[finish.length - 1]);
    await waitFor(() => expect(onSubmit).toHaveBeenCalledOnce());
    invokeClick(screen.getAllByRole("button", { name: "Finish setup" }).at(-1) as HTMLElement);
    expect(onSubmit).toHaveBeenCalledOnce();
    flags.blockOnFinish = true;
    release(null);
    flags.blockOnFinish = false;

    flags.blockOnFinish = true;
    render(
      <SetupWizard
        phone="+919876543210"
        application={application}
        onSubmit={async () => null}
        onSignOut={() => undefined}
      />,
    );
    flags.blockOnFinish = false;
    const starts = screen.getAllByRole("button", { name: "Get started" });
    fireEvent.click(starts[starts.length - 1]);
    for (let step = 0; step < 7; step += 1) {
      fireEvent.click(screen.getAllByRole("button", { name: "Continue" }).at(-1) as HTMLElement);
    }
    flags.blockOnFinish = true;
    fireEvent.click(screen.getAllByRole("button", { name: "Finish setup" }).at(-1) as HTMLElement);
    const confirms = screen.getAllByRole("button", { name: "Finish setup" });
    fireEvent.click(confirms[confirms.length - 1]);
    expect(await screen.findByText("Pharmacy name is required")).toBeTruthy();
    expect(screen.getAllByText("Business profile").length).toBeGreaterThan(0);
    flags.blockOnFinish = false;
  });
});
