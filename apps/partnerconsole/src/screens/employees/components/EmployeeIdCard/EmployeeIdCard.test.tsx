import { act, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Employee, Workplace } from "@/libs/utils/employeesUtils/model";
import { createAppStore } from "@/store";
import * as barcode from "@/screens/employees/model/barcode";
import { EmployeeIdCard } from "./EmployeeIdCard";

function employee(overrides: Partial<Employee> = {}): Employee {
  return {
    id: "E2",
    name: "Ada Boss",
    position: "Pharmacist",
    department: "Front",
    phone: "9876543210",
    email: "ada@example.com",
    address: "12 Market",
    dob: "1990-01-02",
    joinedOn: "2020-01-15",
    employment: "Full-time",
    salary: 25000,
    status: "active",
    pan: "ABCDE1234F",
    aadhaar: "123412341234",
    bankName: "HDFC",
    accountName: "Ada",
    accountNumber: "001",
    ifsc: "HDFC0001234",
    upi: "ada@upi",
    emergencyName: "Bob",
    emergencyPhone: "9999999999",
    note: null,
    bloodGroup: "A+",
    photo: { fileName: "ada.png", contentType: "image/png", url: "/files/ada.png" },
    documents: [],
    ...overrides,
  };
}

const workplace: Workplace = {
  name: "Care Pharmacy",
  tagline: "Open late",
  address: "12 Market",
  city: "Bengaluru",
  state: "Karnataka",
  phone: "080",
  logoUrl: "https://cdn.example/logo.png",
};

function renderCard(person: Employee, place: Workplace = workplace) {
  const onClose = vi.fn();
  const view = render(
    <Provider store={createAppStore()}>
      <EmployeeIdCard employee={person} workplace={place} onClose={onClose} />
    </Provider>,
  );
  return { onClose, ...view };
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("EmployeeIdCard", () => {
  it("prints, restyles, replaces the logo, and closes", async () => {
    const print = vi.fn();
    vi.stubGlobal("print", print);
    URL.createObjectURL = vi.fn(() => "blob:photo");
    URL.revokeObjectURL = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(new Blob(["img"]), { status: 200 })),
    );
    class Reader {
      result: string | ArrayBuffer | null = "data:image/png;base64,aaa";
      onload: null | (() => void) = null;
      readAsDataURL() {
        this.onload?.();
      }
    }
    vi.stubGlobal("FileReader", Reader);
    const view = renderCard(employee());
    expect(screen.getByRole("dialog", { name: /Ada Boss/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Print / Save PDF" }));
    expect(print).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "▯ Vertical" }));
    fireEvent.click(screen.getByRole("button", { name: "▭ Horizontal" }));
    for (const theme of ["Teal", "Blue", "Violet", "Slate", "Gold", "Forest"]) {
      fireEvent.click(screen.getByRole("button", { name: theme }));
    }
    fireEvent.click(screen.getByRole("button", { name: "Change" }));
    const input = document.getElementById("employee-logo-input") as HTMLInputElement;
    fireEvent.change(input, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    expect(screen.getByRole("button", { name: "Reset" })).toBeTruthy();
    await vi.waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.click(screen.getByRole("button", { name: "Reset" }));
    fireEvent.change(input, { target: { files: [] } });
    fireEvent.click(screen.getByRole("dialog").parentElement as HTMLElement);
    expect(view.onClose).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    view.unmount();
  });

  it("shows empty fields, a failed photo, and a non-image logo read", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("no", { status: 400 })),
    );
    class Reader {
      result: ArrayBuffer | null = new ArrayBuffer(2);
      onload: null | (() => void) = null;
      readAsDataURL() {
        this.onload?.();
      }
    }
    vi.stubGlobal("FileReader", Reader);
    const view = renderCard(
      employee({
        name: "",
        department: null,
        dob: null,
        email: null,
        address: null,
        phone: "",
        bloodGroup: null,
        emergencyName: null,
        emergencyPhone: null,
        photo: null,
      }),
      { ...workplace, logoUrl: null, phone: "" },
    );
    expect(screen.getByRole("button", { name: "Upload" })).toBeTruthy();
    const input = document.getElementById("employee-logo-input") as HTMLInputElement;
    fireEvent.change(input, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    expect(screen.queryByRole("button", { name: "Reset" })).toBeNull();
    fireEvent.click(screen.getByRole("dialog"));
    view.unmount();
  });

  it("drops a photo response that arrives after close", async () => {
    let finish: (response: Response) => void = () => undefined;
    URL.createObjectURL = vi.fn(() => "blob:late");
    URL.revokeObjectURL = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            finish = resolve;
          }),
      ),
    );
    const view = renderCard(
      employee({
        photo: { fileName: "late.png", contentType: "image/png", url: "/files/late.png" },
      }),
    );
    view.unmount();
    finish(new Response(new Blob(["img"]), { status: 200 }));
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
      await Promise.resolve();
    });
  });

  it("resolves a photo while mounted, then revokes it, and ignores an empty barcode", async () => {
    URL.createObjectURL = vi.fn(() => "blob:live");
    URL.revokeObjectURL = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(new Blob(["img"]), { status: 200 })),
    );
    const view = renderCard(employee({ joinedOn: "", emergencyPhone: "" }));
    await vi.waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    view.unmount();
    expect(URL.revokeObjectURL).toHaveBeenCalled();
    vi.spyOn(barcode, "code128Bars").mockReturnValue([]);
    renderCard(
      employee({
        id: "",
        name: "Ada  Boss",
        joinedOn: null,
        emergencyName: "Sam",
        emergencyPhone: "",
      }),
      { ...workplace, tagline: "", logoUrl: null },
    );
    fireEvent.click(screen.getByRole("button", { name: "Upload" }));
    const input = document.getElementById("employee-logo-input") as HTMLInputElement;
    class Reader {
      result: string | null = "data:image/png;base64,bbb";
      onload: null | (() => void) = null;
      readAsDataURL() {
        this.onload?.();
      }
    }
    vi.stubGlobal("FileReader", Reader);
    fireEvent.change(input, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reset" }));
  });

  it("clears a photo that fails while the card is open", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("no", { status: 400 })),
    );
    renderCard(employee());
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(screen.getByText("AB")).toBeTruthy();
  });

  it("drops a photo that resolves after the card has closed", async () => {
    const store = createAppStore();
    let resolveBlob: (blob: Blob) => void = () => undefined;
    const pending = new Promise<Blob>((resolve) => {
      resolveBlob = resolve;
    });
    const dispatch = store.dispatch.bind(store);
    store.dispatch = ((action: unknown) => {
      if (typeof action === "function") {
        return Object.assign(pending, { unwrap: () => pending, abort() {} });
      }
      return dispatch(action as never);
    }) as typeof store.dispatch;
    const view = render(
      <Provider store={store}>
        <EmployeeIdCard employee={employee()} workplace={workplace} onClose={vi.fn()} />
      </Provider>,
    );
    view.unmount();
    resolveBlob(new Blob(["img"]));
    await act(async () => {
      await pending;
      await Promise.resolve();
    });
  });
});
