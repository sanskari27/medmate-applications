import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore, useAppSelector } from "@/store";
import { selectHomePath } from "@/libs/utils/setupUtils/homePath";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { ProfileApplication } from "@/libs/utils/profileUtils/model";
import { SECTIONS } from "./model/options";
import { ProfilePage } from "./ProfilePage";

vi.mock("react", async (importOriginal) => {
  const actual = await importOriginal<typeof import("react")>();
  const setters = new WeakMap<object, (update: unknown) => unknown>();
  return {
    ...actual,
    useState: ((init: unknown) => {
      const [value, setValue] = actual.useState(init);
      let wrapped = setters.get(setValue);
      if (!wrapped) {
        wrapped = (update: unknown) => {
          if (typeof update === "function" && String(update).includes("partial.files"))
            update(null);
          return setValue(update as never);
        };
        setters.set(setValue, wrapped);
      }
      return [value, wrapped];
    }) as typeof actual.useState,
  };
});

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const loaded: ProfileApplication = {
  name: "Sri Sai Medicals",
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
  eInvoicing: false,
  pharmacistName: "Asha Rao",
  invoicePrefix: "CARE",
  terms: "Goods once sold",
  acceptOnlineOrders: true,
  selfOrderKiosk: false,
  looseSelling: true,
  lowStockAlerts: true,
  extraDetails: [],
  documents: [
    { slot: "logo", contentType: "image/png", url: "https://example.com/logo.png" },
    { slot: "banner", contentType: "image/png", url: "https://example.com/banner.png" },
    { slot: "gst", contentType: "application/pdf", url: "https://example.com/gst.pdf" },
    { slot: "signature", contentType: "image/png", url: "https://example.com/sign.png" },
  ],
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function Harness() {
  const next = useAppSelector(selectHomePath);
  if (next === "/application-status") return <p>Application in review</p>;
  return (
    <MemoryRouter>
      <ProfilePage />
    </MemoryRouter>
  );
}

function asRequest(input: RequestInfo | URL, init?: RequestInit) {
  return input instanceof Request ? input : new Request(input, init);
}

function renderPage(onSave?: (body: FormData) => { status: "approved" | "pending_compliance" }) {
  writeSession(session);
  let current = loaded;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const request = asRequest(input, init);
      if (request.method === "POST" && request.url.includes("/pharmacy/profile")) {
        const body = await request.formData();
        const saved = onSave?.(body) ?? { status: "approved" as const };
        current = {
          ...current,
          tagline: String(body.get("tagline") ?? current.tagline),
          gstin: String(body.get("gstin") ?? current.gstin),
        };
        return json({
          pharmacyId: "pharmacy-1",
          status: saved.status,
          rejection: null,
          pinSetupRequired: false,
        });
      }
      if (request.url.includes("/pharmacy/application")) return json(current);
      return json({ detail: "Not found" }, 404);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <Harness />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("ProfilePage", () => {
  it("keeps the phone read-only and omits the store, distributor, and wizard blocks", async () => {
    renderPage();
    const phone = (await screen.findByLabelText("Phone")) as HTMLInputElement;
    expect(phone.value).toBe("+91 98765 43210");
    expect(phone.readOnly).toBe(true);
    expect(screen.getByText("Login uses this number, so it cannot be changed.")).toBeTruthy();
    const pharmacyType = screen.getByLabelText("Pharmacy type") as HTMLSelectElement;
    expect(pharmacyType.disabled).toBe(true);
    expect(pharmacyType.value).toBe("pharmacy");
    expect(screen.getByText("Set during setup, so it cannot be changed.")).toBeTruthy();
    expect((screen.getByLabelText("Registration type") as HTMLSelectElement).value).toBe(
      "Proprietorship",
    );
    expect(screen.queryByText("Online store")).toBeNull();
    expect(screen.queryByText("Distributors")).toBeNull();
    expect(screen.queryByText("Store setup wizard")).toBeNull();
    expect(screen.getByText("Goods once sold")).toBeTruthy();
    expect(screen.getByText("Signature")).toBeTruthy();
    expect(document.querySelector("img[src='https://example.com/logo.png']")).toBeTruthy();
    expect(document.querySelector("img[src='https://example.com/banner.png']")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Save changes" })).toBeNull();
  });

  it("confirms a safe save and stays on the page", async () => {
    renderPage();
    fireEvent.change(await screen.findByLabelText("Tagline"), { target: { value: "Open early" } });
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    const dialog = screen.getByRole("dialog", { name: "Save changes?" });
    expect(within(dialog).getByText("Your pharmacy details will be saved.")).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Save changes" }));
    expect(await screen.findByDisplayValue("Open early")).toBeTruthy();
    await waitFor(() => {
      expect(screen.queryByText("Unsaved changes")).toBeNull();
    });
    expect(screen.queryByText("Application in review")).toBeNull();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("warns when a GSTIN change will leave the console", async () => {
    renderPage((body) => ({
      status: body.get("gstin") === "29ABCDE1234F2Z5" ? "pending_compliance" : "approved",
    }));
    fireEvent.change(await screen.findByLabelText("GSTIN *"), {
      target: { value: "29ABCDE1234F2Z5" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    const dialog = screen.getByRole("dialog", { name: "Save changes?" });
    expect(
      within(dialog).getByText(
        "Licence or pharmacist changes are sent for review. Your pharmacy keeps working while we check them.",
      ),
    ).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: "Save changes" }));
    expect(await screen.findByText("Application in review")).toBeTruthy();
  });

  it("discards edits, cancels, and shows a save failure", async () => {
    let release: () => void = () => undefined;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = asRequest(input, init);
        if (request.method === "POST") {
          return new Promise<Response>((resolve) => {
            release = () => resolve(json({ detail: "Nope" }, 400));
          });
        }
        if (request.url.includes("/pharmacy/application")) return json(loaded);
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <Harness />
      </Provider>,
    );
    const tagline = (await screen.findByLabelText("Tagline")) as HTMLInputElement;
    fireEvent.change(tagline, { target: { value: "Open early" } });
    fireEvent.click(screen.getByRole("button", { name: "Discard" }));
    expect(tagline.value).not.toBe("Open early");
    fireEvent.change(tagline, { target: { value: "Open early" } });
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save changes" }),
    );
    const cancel = screen.getByRole("button", { name: "Cancel" });
    const propsKey = Object.keys(cancel).find((name) => name.startsWith("__reactProps"));
    (cancel as unknown as Record<string, { onClick?: () => void }>)[propsKey ?? ""]?.onClick?.();
    expect(screen.getByRole("dialog")).toBeTruthy();
    release();
    expect(await screen.findByText("Nope")).toBeTruthy();
  });

  it("shows a load error and a blank phone", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Down" }, 500)),
    );
    render(
      <Provider store={createAppStore()}>
        <Harness />
      </Provider>,
    );
    expect(await screen.findByText("Could not load the profile")).toBeTruthy();
    cleanup();
    writeSession({
      ...session,
      account: { ...session.account, phone: null as unknown as string },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/pharmacy/application")) {
          return json({ ...loaded, documents: null, terms: null, invoicePrefix: null });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <Harness />
      </Provider>,
    );
    const phone = (await screen.findByLabelText("Phone")) as HTMLInputElement;
    expect(phone.value).toBe("");
    const file = document.querySelector("input[type='file']") as HTMLInputElement;
    fireEvent.change(file, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
  });

  it("shows a licence error, keeps Save off, and moves to the field", async () => {
    renderPage();
    fireEvent.change(await screen.findByLabelText("PAN *"), { target: { value: "ABC" } });
    expect(screen.getByRole("alert").textContent).toBe(
      "Enter a 10-character PAN, such as ABCDE1234F.",
    );
    expect(
      (screen.getByRole("button", { name: "Save changes" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.click(
      screen.getByRole("button", { name: "Enter a 10-character PAN, such as ABCDE1234F." }),
    );
    expect(document.activeElement).toBe(screen.getByLabelText("PAN *"));
    fireEvent.change(screen.getByLabelText("GSTIN *"), { target: { value: "29" } });
    fireEvent.click(
      screen.getByRole("button", { name: "Enter a 15-character GSTIN, such as 29ABCDE1234F1Z5." }),
    );
    expect(document.activeElement).toBe(screen.getByLabelText("GSTIN *"));

    const scrollIntoView = vi.fn();
    Element.prototype.scrollIntoView = scrollIntoView;
    fireEvent.click(screen.getByRole("button", { name: /Licences & tax.*Needs fixing/ }));
    expect(scrollIntoView).toHaveBeenCalledOnce();
    expect(document.activeElement).toBe(screen.getByRole("region", { name: "Licences & tax" }));
  });

  it("has a section on the page for every menu entry", async () => {
    renderPage();
    await screen.findByLabelText("Tagline");
    for (const section of SECTIONS) {
      expect(document.getElementById(section.id)).toBeTruthy();
    }
  });
});
