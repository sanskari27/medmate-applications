import type { DiscountKind } from "@/libs/utils/billingUtils/model";
import type { Tender } from "@/services/billing";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { BillingSettlement } from ".";
import type { BillTotals } from "../../billingView";

const totals: BillTotals = {
  lines: 1,
  units: 2,
  subtotal: 60,
  offers: 6,
  lineExtra: 0,
  billOff: 2,
  savings: 8,
  taxable: 46,
  cgst: 2.5,
  sgst: 2.5,
  gst: 5,
  payable: 50,
  costFloor: 20,
};

function Harness({
  needsRx = false,
  chargeAllowed = true,
  ready = false,
  chargeHint = "Enter the customer's name.",
  charging = false,
  error = null as string | null,
  change = 0,
  balance = 50,
  cost = false,
  hideDiscount = false,
  purchaseSummary = false,
  startDiscount = "none" as DiscountKind,
  discountFault = null as { source: string; tick: number } | null,
  discountError = null as string | null,
}: {
  needsRx?: boolean;
  chargeAllowed?: boolean;
  ready?: boolean;
  chargeHint?: string | null;
  charging?: boolean;
  error?: string | null;
  change?: number;
  balance?: number;
  cost?: boolean;
  hideDiscount?: boolean;
  purchaseSummary?: boolean;
  startDiscount?: DiscountKind;
  discountFault?: { source: string; tick: number } | null;
  discountError?: string | null;
}) {
  const [name, setName] = useState("");
  const [hospitalId, setHospitalId] = useState("");
  const [phone, setPhone] = useState("");
  const [doctor, setDoctor] = useState("");
  const [rx, setRx] = useState("");
  const [discountType, setDiscountType] = useState<DiscountKind>(startDiscount);
  const [discountValue, setDiscountValue] = useState(0);
  const [cash, setCash] = useState("");
  const [tender, setTender] = useState<Tender>("cash");
  const [walkIn, setWalkIn] = useState(false);
  const onCharge = vi.fn();
  return (
    <BillingSettlement
      patientName={name}
      patientPhone={phone}
      prescribedBy={doctor}
      prescriptionNumber={rx}
      needsRx={needsRx}
      discountType={discountType}
      discountValue={discountValue}
      discountFault={discountFault}
      discountError={discountError}
      cashReceived={cash}
      totals={totals}
      change={change}
      balance={balance}
      chargeAllowed={chargeAllowed}
      ready={ready}
      chargeHint={chargeHint}
      charging={charging}
      error={error}
      onPatient={(nextName, nextPhone) => {
        setName(nextName);
        setPhone(nextPhone);
      }}
      onPrescription={(nextDoctor, nextRx) => {
        setDoctor(nextDoctor);
        setRx(nextRx);
      }}
      onDiscountType={setDiscountType}
      onDiscountValue={setDiscountValue}
      onCash={setCash}
      onCharge={onCharge}
      tender={tender}
      onTender={setTender}
      walkIn={walkIn}
      onWalkIn={setWalkIn}
      cost={cost}
      hideDiscount={hideDiscount}
      purchaseSummary={purchaseSummary}
      hospitals={[{ id: "h1", name: "City Hospital", phone: "9886012345" }]}
      hospitalId={hospitalId}
      onHospital={setHospitalId}
    />
  );
}

describe("BillingSettlement", () => {
  it("needs the doctor at the counter but not on a hospital bill", () => {
    render(
      <MemoryRouter>
        <Harness needsRx />
      </MemoryRouter>,
    );
    expect(screen.getByLabelText("Prescribed by *")).toHaveProperty("required", true);
    cleanup();
    render(
      <MemoryRouter>
        <Harness needsRx cost />
      </MemoryRouter>,
    );
    expect(screen.getByLabelText("Prescribed by")).toHaveProperty("required", false);
  });

  afterEach(() => cleanup());
  it("collects a cash customer and a percent discount", () => {
    render(
      <MemoryRouter>
        <Harness />
      </MemoryRouter>,
    );
    expect(screen.getByText("No prescription on this bill")).toBeTruthy();
    expect((screen.getByRole("radio", { name: "Details" }) as HTMLInputElement).checked).toBe(true);
    expect(screen.getByText(/Name required/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Customer name"), { target: { value: " Ada " } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "98ab86012345999" } });
    expect(screen.getByText(/Ada/)).toBeTruthy();
    expect(
      screen.getByRole("link", { name: "Find this phone in sales" }).getAttribute("href"),
    ).toBe("/sales?q=9886012345");
    expect(screen.getByText(/Cash is collected at the counter/)).toBeTruthy();
    expect(screen.queryByRole("radio", { name: "COD" })).toBeNull();
    fireEvent.click(screen.getByRole("radio", { name: "UPI" }));
    expect(screen.getByText("Collected with the tender chosen for this bill.")).toBeTruthy();
    expect(screen.queryByLabelText("Reference number")).toBeNull();
    fireEvent.click(screen.getByRole("radio", { name: "Card" }));
    expect(screen.queryByLabelText("Reference number")).toBeNull();
    fireEvent.click(screen.getByRole("radio", { name: "Udhaar" }));
    expect(screen.getByText("On the customer's khata. Settled later.")).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "Walk In" }));
    expect(screen.getByText("Walk - In · 9999999999")).toBeTruthy();
    expect(screen.queryByLabelText("Phone")).toBeNull();
    expect((screen.getByRole("radio", { name: "Udhaar" }) as HTMLInputElement).disabled).toBe(true);
    expect(screen.getByText("Walk-in bills must be paid in full.")).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "Details" }));
    expect(screen.getByLabelText("Phone")).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "Cash" }));
    expect(screen.getByText(/Cash is collected at the counter/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "percent" } });
    fireEvent.change(screen.getByLabelText("Percent"), { target: { value: "5" } });
    fireEvent.change(screen.getByLabelText("Extra discount"), { target: { value: "flat" } });
    fireEvent.change(screen.getByLabelText("Rupees"), { target: { value: "2" } });
    fireEvent.change(screen.getByLabelText("Amount Received"), { target: { value: "60a.50" } });
    expect((screen.getByLabelText("Amount Received") as HTMLInputElement).value).toBe("60.50");
    expect(screen.getByText("Enter the customer's name.")).toBeTruthy();
    expect(screen.getByText("-₹6.00")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));
  });

  it("asks for a prescription and hides Charge when the role cannot post", () => {
    const { rerender } = render(
      <MemoryRouter>
        <Harness needsRx error="The bill could not be saved" ready charging={false} />
      </MemoryRouter>,
    );
    fireEvent.change(screen.getByLabelText("Prescribed by *"), { target: { value: "Rao" } });
    fireEvent.change(screen.getByLabelText("Prescription number"), { target: { value: "RX-1" } });
    expect((screen.getByLabelText("Prescribed by *") as HTMLInputElement).value).toBe("Rao");
    expect((screen.getByLabelText("Prescription number") as HTMLInputElement).value).toBe("RX-1");
    expect(screen.getByRole("alert").textContent).toBe("The bill could not be saved");
    fireEvent.click(screen.getByRole("button", { name: "Charge" }));

    rerender(
      <MemoryRouter>
        <Harness chargeAllowed={false} ready change={10} balance={0} chargeHint={null} />
      </MemoryRouter>,
    );
    expect(screen.queryByRole("button", { name: "Charge" })).toBeNull();
    expect(screen.getByText("₹10.00")).toBeTruthy();
  });

  it("shows a known customer and the credit limit before Charge", () => {
    render(
      <MemoryRouter>
        <BillingSettlement
          patientName="Ada"
          patientPhone="9886012345"
          prescribedBy=""
          prescriptionNumber=""
          needsRx={false}
          discountType="none"
          discountValue={0}
          cashReceived=""
          totals={totals}
          change={0}
          balance={50}
          chargeAllowed
          ready
          chargeHint={null}
          charging={false}
          error={null}
          onPatient={() => undefined}
          onPrescription={() => undefined}
          onDiscountType={() => undefined}
          onDiscountValue={() => undefined}
          onCash={() => undefined}
          onCharge={() => undefined}
          tender="udhaar"
          onTender={() => undefined}
          hospitals={[]}
          hospitalId=""
          onHospital={() => undefined}
          customer={{
            known: true,
            phone: "9886012345",
            name: "Ada",
            creditLimit: "500.00",
            outstanding: "24.00",
          }}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText(/Known customer/)).toBeTruthy();
    expect(screen.getByText(/Credit limit ₹500.00/)).toBeTruthy();
    expect(screen.getByText(/Outstanding ₹24.00/)).toBeTruthy();
  });

  it("bills a hospital on account and hides discount on purchase rate", () => {
    render(<Harness cost hideDiscount purchaseSummary />);
    expect(
      screen.getByText("Added to this hospital's outstanding. Settle it from Hospitals."),
    ).toBeTruthy();
    expect(screen.getByText("Purchase value")).toBeTruthy();
    expect(screen.queryByText("Offer discount")).toBeNull();
    expect(screen.queryByLabelText("Extra discount")).toBeNull();
    expect(screen.queryByRole("radio", { name: "Cash" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Hospital"), { target: { value: "h1" } });
    expect((screen.getByLabelText("Hospital") as HTMLSelectElement).value).toBe("h1");
    expect((screen.getByLabelText("Hospital") as HTMLSelectElement).className).toContain("w-full");
    expect(screen.getByLabelText("Hospital").closest("[class*='col-span-2']")).toBeTruthy();
  });

  it("marks an over-cap bill discount and shakes again on the next refuse", () => {
    const { rerender } = render(
      <MemoryRouter>
        <Harness startDiscount="percent" discountFault={{ source: "bill", tick: 1 }} />
      </MemoryRouter>,
    );
    const percent = screen.getByLabelText("Percent");
    expect(percent.getAttribute("aria-invalid")).toBe("true");
    expect(percent.className).toContain("pd-shake-odd");
    expect(screen.getByLabelText("Extra discount").className).toContain("pd-shake-odd");
    rerender(
      <MemoryRouter>
        <Harness
          startDiscount="percent"
          discountFault={{ source: "bill", tick: 2 }}
          discountError="Staff can give up to 10% off. Enter 10 or less."
        />
      </MemoryRouter>,
    );
    expect(screen.getByLabelText("Percent").className).toContain("pd-shake-even");
    expect(screen.getByText("Staff can give up to 10% off. Enter 10 or less.")).toBeTruthy();
  });
});
