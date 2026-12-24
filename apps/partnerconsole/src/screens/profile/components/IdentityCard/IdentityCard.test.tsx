import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { ProfileDocument, ProfileForm } from "@/libs/utils/profileUtils/model";
import { LICENCES } from "@/screens/profile/model/options";
import { IdentityCard } from "./IdentityCard";

function draft(patch: Partial<ProfileForm> = {}) {
  return {
    name: "Sri Sai",
    city: "Bengaluru",
    gstin: "29ABCDE1234F1Z5",
    pan: "ABCDE1234F",
    drugLicenceNo: "DL-1",
    fssaiNo: " ",
    tradeLicenceNo: "",
    removeLogo: false,
    removeBanner: false,
    files: {},
    ...patch,
  } as ProfileForm;
}

function stored(slot: string): ProfileDocument {
  return { slot, contentType: "image/png", url: `https://example.com/${slot}.png` };
}

describe("IdentityCard", () => {
  it("replaces and removes the logo and the banner", () => {
    const onChange = vi.fn();
    const file = new File(["a"], "a.png", { type: "image/png" });
    const view = render(
      <IdentityCard
        draft={draft()}
        phone="9886012345"
        documents={[stored("logo"), stored("banner")]}
        onChange={onChange}
      />,
    );
    const [banner, logo] = view.container.querySelectorAll("input[type='file']");
    fireEvent.change(banner, { target: { files: [file] } });
    fireEvent.change(logo, { target: { files: [file] } });
    fireEvent.click(screen.getByRole("button", { name: "Remove Store banner" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Logo" }));
    expect(onChange.mock.calls).toEqual([
      [{ removeBanner: false, files: { banner: file } }],
      [{ removeLogo: false, files: { logo: file } }],
      [{ removeBanner: true, files: { banner: undefined } }],
      [{ removeLogo: true, files: { logo: undefined } }],
    ]);
  });

  it("counts a licence only when it has a number and a file", () => {
    const file = new File(["a"], "a.pdf", { type: "application/pdf" });
    const view = render(
      <IdentityCard
        draft={draft({ files: { pan: file } })}
        phone=""
        documents={[stored("gst"), stored("fssai")]}
        onChange={() => undefined}
      />,
    );
    expect(screen.getByText("2 of 5 licences added")).toBeTruthy();
    expect(screen.getByText("Bengaluru")).toBeTruthy();
    view.rerender(
      <IdentityCard
        draft={draft({ name: " ", fssaiNo: "F-1", tradeLicenceNo: "T-1" })}
        phone=""
        documents={LICENCES.map((licence) => stored(licence.slot))}
        onChange={() => undefined}
      />,
    );
    expect(screen.getByText("5 of 5 licences added")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Your pharmacy" })).toBeTruthy();
  });
});
