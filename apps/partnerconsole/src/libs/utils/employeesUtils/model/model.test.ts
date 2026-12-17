import { describe, expect, it } from "vitest";
import {
  activeEmployeeCount,
  barPercent,
  blankDraft,
  canOpenEmployees,
  countByPosition,
  documentTotals,
  draftFromEmployee,
  draftIsValid,
  draftProblem,
  employeeAccess,
  employeeTenure,
  employeesCsv,
  employmentCount,
  filterEmployees,
  formatDayText,
  idCardValidThrough,
  inr,
  isValidIfsc,
  monthlyPayroll,
  nationalPhoneDigits,
  payload,
  salaryAmount,
  todayYmd,
  toFormData,
  type Employee,
  type EmployeeDraft,
} from "./model";

function employee(overrides: Partial<Employee> = {}): Employee {
  return {
    id: "E2",
    name: "Ada",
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
    note: 'Says "hi"',
    bloodGroup: "A+",
    photo: null,
    documents: [],
    ...overrides,
  };
}

function draft(overrides: Partial<EmployeeDraft> = {}): EmployeeDraft {
  return { ...blankDraft(new Date(2026, 0, 5)), name: "Ada", phone: "9876543210", ...overrides };
}

describe("employee model", () => {
  it("reads access from the owner role or from permissions", () => {
    expect(employeeAccess("owner", undefined)).toEqual({
      create: true,
      update: true,
      inactivate: true,
    });
    expect(employeeAccess("staff", ["employees:create", "employees:update"])).toEqual({
      create: true,
      update: true,
      inactivate: false,
    });
    expect(employeeAccess("staff", undefined).create).toBe(false);
    expect(canOpenEmployees("owner", undefined)).toBe(true);
    expect(canOpenEmployees("staff", ["employees:read"])).toBe(true);
    expect(canOpenEmployees("staff", [])).toBe(false);
    expect(canOpenEmployees(null, undefined)).toBe(false);
  });

  it("builds a blank draft and accepts a valid one", () => {
    expect(todayYmd(new Date(2026, 0, 5))).toBe("2026-01-05");
    expect(todayYmd()).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    const blank = blankDraft(new Date(2026, 0, 5));
    expect(blank.joinedOn).toBe("2026-01-05");
    expect(blank.position).toBe("Pharmacist");
    expect(draftIsValid(blank)).toBe(false);
    expect(draftIsValid(draft())).toBe(true);
    expect(draftIsValid(draft({ salary: "" }))).toBe(true);
    expect(draftIsValid(draft({ salary: "1.5" }))).toBe(false);
    expect(draftIsValid(draft({ salary: "-1" }))).toBe(false);
    expect(draftIsValid(draft({ salary: "nope" }))).toBe(false);
    expect(draftIsValid(draft({ name: "  " }))).toBe(false);
    expect(draftIsValid(draft({ phone: "  " }))).toBe(false);
    expect(draftIsValid(draft({ position: "" }))).toBe(false);
    expect(draftIsValid(draft({ ifsc: "bad" }))).toBe(false);
    expect(draftIsValid(draft({ ifsc: "hdfc0001234" }))).toBe(true);
    expect(draftProblem(draft({ phone: "123" }))).toBe("Phone is invalid");
    expect(draftIsValid(draft({ phone: "98765 43210" }))).toBe(true);
    expect(draftProblem(draft({ email: "nope" }))).toBe("Email is invalid");
    expect(draftProblem(draft({ email: `${"a".repeat(158)}@x.co` }))).toBe("Email is invalid");
    expect(draftProblem(draft({ aadhaar: "1234" }))).toBe("Aadhaar is invalid");
    expect(draftIsValid(draft({ aadhaar: "234412341234" }))).toBe(true);
    expect(draftProblem(draft({ pan: "bad" }))).toBe("PAN is invalid");
    expect(draftProblem(draft({ emergencyPhone: "12" }))).toBe("Emergency phone is invalid");
    expect(nationalPhoneDigits("09886012345")).toBe("9886012345");
    expect(nationalPhoneDigits("919876543210")).toBe("9876543210");
    expect(isValidIfsc("HDFC0001234")).toBe(true);
    expect(isValidIfsc("nope")).toBe(false);
    expect(salaryAmount(draft({ salary: "" }))).toBe(0);
    expect(salaryAmount(draft({ salary: "1200" }))).toBe(1200);
  });

  it("copies an employee into a draft, including empty optional fields", () => {
    const filled = draftFromEmployee(employee());
    expect(filled.email).toBe("ada@example.com");
    expect(filled.salary).toBe("25000");
    const empty = draftFromEmployee(
      employee({
        email: null,
        dob: null,
        bloodGroup: null,
        address: null,
        department: null,
        joinedOn: null,
        salary: 0,
        pan: null,
        aadhaar: null,
        bankName: null,
        accountName: null,
        accountNumber: null,
        ifsc: null,
        upi: null,
        emergencyName: null,
        emergencyPhone: null,
        note: null,
      }),
    );
    expect(empty.email).toBe("");
    expect(empty.salary).toBe("");
    expect(empty.department).toBe("");
  });

  it("serialises a payload and a multipart body", () => {
    const body = payload(
      draft({ name: " Ada ", ifsc: "hdfc0001234", emergencyPhone: "9999999999" }),
    );
    expect(body.name).toBe("Ada");
    expect(body.ifsc).toBe("HDFC0001234");
    expect(body.emergencyPhone).toBe("9999999999");
    expect(body.removePhoto).toBeUndefined();
    expect(payload(draft(), true).removePhoto).toBe(true);
    const photo = new File(["pic"], "ada.png", { type: "image/png" });
    const document = new File(["doc"], "aadhaar.pdf", { type: "application/pdf" });
    const withFiles = toFormData(draft(), photo, true, [{ label: "Aadhaar card", file: document }]);
    expect(withFiles.get("photo")).toBe(photo);
    expect(withFiles.getAll("documentTypes")).toEqual(["Aadhaar card"]);
    expect(withFiles.getAll("documents")).toEqual([document]);
    expect(withFiles.get("removePhoto")).toBe("true");
    const plain = toFormData(draft(), null, false, []);
    expect(plain.has("photo")).toBe(false);
    expect(plain.getAll("documents")).toEqual([]);
  });

  it("filters, counts, and exports the register", () => {
    const rows = [
      employee({
        id: "E2",
        name: 'Ada "Boss"',
        position: "Pharmacist",
        status: "active",
        documents: [],
      }),
      employee({
        id: "E1",
        name: "Bea",
        position: "Cashier",
        status: "inactive",
        employment: "Part-time",
        department: null,
        salary: 0,
        documents: [
          {
            id: "d1",
            label: "PAN card",
            fileName: "pan.pdf",
            contentType: "application/pdf",
            url: "/pan",
          },
        ],
      }),
    ];
    expect(
      filterEmployees(rows, { query: "", position: "all", status: "all" }).map((row) => row.id),
    ).toEqual(["E1", "E2"]);
    expect(
      filterEmployees(rows, { query: "bea", position: "Cashier", status: "inactive" }),
    ).toHaveLength(1);
    expect(
      filterEmployees(rows, { query: "missing", position: "all", status: "all" }),
    ).toHaveLength(0);
    expect(
      filterEmployees(rows, { query: "", position: "Pharmacist", status: "active" }),
    ).toHaveLength(1);
    expect(
      filterEmployees(
        [...rows, employee({ id: "E4", position: "Pharmacist", status: "inactive" })],
        { query: "", position: "all", status: "active" },
      ).map((row) => row.id),
    ).toEqual(["E2"]);
    expect(countByPosition(rows)).toEqual([
      ["Pharmacist", 1],
      ["Cashier", 1],
    ]);
    expect(countByPosition([rows[0]!, employee({ id: "E3", position: "Pharmacist" })])[0]).toEqual([
      "Pharmacist",
      2,
    ]);
    expect(employmentCount(rows, "Part-time")).toBe(1);
    expect(documentTotals(rows)).toEqual({ total: 1, missing: 1 });
    expect(activeEmployeeCount(rows)).toBe(1);
    expect(monthlyPayroll(rows)).toBe(25000);
    const csv = employeesCsv(rows);
    expect(csv).toContain('"Ada ""Boss"""');
    expect(csv).toContain("Bob 9999999999");
    expect(
      employeesCsv([
        employee({
          email: null,
          dob: null,
          joinedOn: null,
          pan: null,
          aadhaar: null,
          bankName: null,
          accountName: null,
          accountNumber: null,
          ifsc: null,
          upi: null,
          emergencyName: "Bob",
          emergencyPhone: null,
          address: null,
          department: null,
        }),
      ]),
    ).toContain("Bob ");
    expect(employeesCsv([employee({ emergencyName: null })])).not.toContain("Bob");
    expect(inr(25000)).toBe("₹25,000");
    expect(barPercent(1, 0)).toBe(0);
    expect(barPercent(1, 4)).toBe(25);
  });

  it("describes tenure and dates", () => {
    const now = Date.parse("2026-06-15T00:00:00Z");
    expect(employeeTenure("", now)).toBe("—");
    expect(employeeTenure("not-a-date", now)).toBe("—");
    expect(employeeTenure("2026-06-01", now)).toBe("0m");
    expect(employeeTenure("2024-01-01", now)).toMatch(/y/);
    expect(formatDayText("not-a-date")).toBe("—");
    expect(formatDayText("2026-01-15")).toContain("2026");
    expect(idCardValidThrough("not-a-date")).toBe("—");
    expect(idCardValidThrough("2020-01-15")).toContain("2023");
  });
});
