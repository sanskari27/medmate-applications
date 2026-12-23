import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { PIN_MESSAGE } from "@/components/organisms/PharmacyPin/pin";
import type { ProfileDocument, ProfileForm } from "@/libs/utils/profileUtils/model";
import { BusinessCard } from "./BusinessCard";

function draft(patch: Partial<ProfileForm> = {}): ProfileForm {
  return {
    name: "Sri Sai",
    tagline: "",
    email: "",
    address: "",
    city: "",
    state: "",
    pincode: "",
    latitude: 12.9,
    longitude: 77.5,
    businessTypes: [],
    industry: "",
    registrationType: "",
    pharmacyType: "pharmacy",
    gstin: "",
    pan: "",
    drugLicenceNo: "",
    fssaiNo: "",
    tradeLicenceNo: "",
    enableTds: false,
    enableTcs: false,
    eInvoicing: false,
    pharmacistName: "",
    extraDetails: [],
    openingHours: [],
    includeOpeningHours: false,
    removeLogo: false,
    removeBanner: false,
    files: {},
    ...patch,
  };
}

const documents: ProfileDocument[] = [
  { slot: "logo", contentType: "image/png", url: "https://example.com/logo.png" },
  { slot: "banner", contentType: "image/png", url: "https://example.com/banner.png" },
];

describe("BusinessCard", () => {
  it("edits the business fields and accepts a map pin", () => {
    const onChange = vi.fn();
    const logo = new File(["a"], "logo.png", { type: "image/png" });
    const banner = new File(["b"], "banner.png", { type: "image/png" });
    const view = render(
      <BusinessCard draft={draft()} phone="9886012345" documents={documents} onChange={onChange} />,
    );
    const logoInput = view.container.querySelectorAll("input[type='file']")[0];
    const bannerInput = view.container.querySelectorAll("input[type='file']")[1];
    fireEvent.change(logoInput, { target: { files: [logo] } });
    fireEvent.change(bannerInput, { target: { files: [banner] } });
    expect(onChange).toHaveBeenCalledWith({ removeLogo: false, files: { logo } });
    expect(onChange).toHaveBeenCalledWith({ removeBanner: false, files: { banner } });
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[0]);
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[1]);
    expect(onChange).toHaveBeenCalledWith({ removeLogo: true, files: { logo: undefined } });
    expect(onChange).toHaveBeenCalledWith({ removeBanner: true, files: { banner: undefined } });

    fireEvent.change(screen.getByLabelText("Business Name *"), { target: { value: "New" } });
    fireEvent.change(screen.getByLabelText("Tagline"), { target: { value: "Late" } });
    fireEvent.change(screen.getByLabelText("Company E-Mail"), { target: { value: "a@b.c" } });
    fireEvent.change(screen.getByLabelText("Billing Address"), { target: { value: "Road" } });
    fireEvent.change(screen.getByLabelText("City"), { target: { value: "Bengaluru" } });
    fireEvent.change(screen.getByLabelText("Pincode"), { target: { value: "560001" } });
    fireEvent.change(screen.getByLabelText("State"), { target: { value: "Karnataka" } });
    expect(onChange).toHaveBeenCalledWith({ state: "Karnataka" });

    const frame = screen.getByTitle("Pharmacy location map") as HTMLIFrameElement;
    const fake = { postMessage() {} };
    Object.defineProperty(frame, "contentWindow", { configurable: true, get: () => fake });
    window.dispatchEvent(
      new MessageEvent("message", {
        origin: window.location.origin,
        data: {
          type: PIN_MESSAGE,
          latitude: 1,
          longitude: 2,
          address: "Lane",
          city: "Bengaluru",
          state: "Karnataka",
          pincode: "560001",
        },
        source: fake as unknown as MessageEventSource,
      }),
    );
    expect(onChange).toHaveBeenCalledWith(
      expect.objectContaining({ latitude: 1, longitude: 2, address: "Lane" }),
    );

    view.rerender(
      <BusinessCard
        draft={draft({ files: { banner } })}
        phone=""
        documents={documents}
        onChange={onChange}
      />,
    );
    view.rerender(
      <BusinessCard
        draft={draft({
          address: "Kept",
          city: "Kept",
          state: "Karnataka",
          pincode: "560001",
          removeLogo: true,
          removeBanner: true,
          files: { logo, banner: "nope" as unknown as File },
        })}
        phone="9886012345"
        documents={[]}
        onChange={onChange}
      />,
    );
    expect(screen.getAllByDisplayValue("Kept").length).toBeGreaterThan(0);
  });
});
