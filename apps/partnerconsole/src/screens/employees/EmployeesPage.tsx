import { useEffect, useState, type ChangeEvent } from "react";
import {
  Box,
  Button,
  CardLine,
  DataTable,
  FitText,
  Heading,
  Input,
  Select,
  Stack,
  Text,
} from "@medmate/ui";

import { useTableQuery } from "@/libs/hooks/useTableQuery";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import {
  createEmployee,
  loadEmployees,
  selectEmployees,
  selectEmployeesSave,
  updateEmployee,
} from "@/store/slices/employees";
import { EmployeeForm } from "./components/EmployeeForm";
import { EmployeeIdCard } from "./components/EmployeeIdCard";
import {
  POSITIONS,
  activeEmployeeCount,
  barPercent,
  countByPosition,
  documentTotals,
  employeeAccess,
  employeeTenure,
  employmentCount,
  filterEmployees,
  formatDayText,
  inr,
  monthlyPayroll,
  payload,
  toFormData,
  type Employee,
  type EmployeeDraft,
  type PendingDocument,
} from "@/libs/utils/employeesUtils/model";

export function EmployeesPage() {
  const { session } = useAuthState();
  const access = employeeAccess(session?.account.pharmacyRole, session?.account.permissions);
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectEmployees);
  const saveState = useAppSelector(selectEmployeesSave);
  useEffect(() => {
    void dispatch(loadEmployees());
  }, [dispatch]);
  const [query, setQuery] = useTableQuery("employees");
  const [position, setPosition] = useState("all");
  const [status, setStatus] = useState("all");
  const [editing, setEditing] = useState<Employee | "new" | null>(null);
  const [idCardOf, setIdCardOf] = useState<Employee | null>(null);
  const [error, setError] = useState<string | null>(null);
  const employees = list.data?.employees ?? [];
  const workplace = list.data?.workplace;
  const rows = filterEmployees(employees, { query, position, status });
  const active = activeEmployeeCount(employees);
  const payroll = monthlyPayroll(employees);
  const average = active ? Math.round(payroll / active) : 0;
  const documents = documentTotals(employees);
  const byPosition = countByPosition(employees);
  const positionMax = Math.max(1, ...byPosition.map((entry) => entry[1]));
  const now = Date.now();
  usePageExport({
    run: () =>
      saveServerCsv(
        "employees.csv",
        withQuery("/pharmacy/employees/export", {
          q: query.trim() || undefined,
          position: position === "all" ? undefined : position,
          status: status === "all" ? undefined : status,
        }),
      ),
  });

  async function save(
    draft: EmployeeDraft,
    photo: File | null,
    removePhoto: boolean,
    pending: PendingDocument[],
  ) {
    setError(null);
    const current = editing !== "new" && editing ? editing : null;
    const onlyInactive =
      current &&
      !access.update &&
      access.inactivate &&
      draft.status === "inactive" &&
      current.status !== "inactive";
    const body = onlyInactive
      ? { status: "inactive" as const }
      : photo || removePhoto || pending.length
        ? toFormData(draft, photo, removePhoto, pending)
        : payload(draft, removePhoto);
    const result = current
      ? await dispatch(
          updateEmployee({
            code: current.id,
            body: onlyInactive ? { status: "inactive" } : body,
          }),
        )
      : await dispatch(createEmployee(body as ReturnType<typeof payload>));
    if (result.meta.requestStatus === "rejected") {
      setError(problemMessage(result.payload, "Could not save this employee"));
      return;
    }
    setEditing(null);
  }

  if (list.status === "loading") {
    return <Text className="text-sm text-muted">Loading employees</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.status === "failed" ? (
        <Text className="mb-3 text-13 font-bold text-rose">
          {problemMessage(list.error, "Could not load employees")}
        </Text>
      ) : null}
      <Stack direction="row" align="center" wrap className="mb-4 gap-2">
        <Select
          aria-label="Position"
          className="w-[170px] text-13"
          value={position}
          onChange={(event: ChangeEvent<HTMLSelectElement>) => setPosition(event.target.value)}
        >
          <option value="all">All positions</option>
          {POSITIONS.map((item) => (
            <option key={item} value={item}>
              {item}
            </option>
          ))}
        </Select>
        <Select
          aria-label="Status"
          className="w-[130px] text-13"
          value={status}
          onChange={(event: ChangeEvent<HTMLSelectElement>) => setStatus(event.target.value)}
        >
          <option value="all">All status</option>
          <option value="active">Active</option>
          <option value="inactive">Inactive</option>
        </Select>
        <Stack
          direction="row"
          align="center"
          className="min-w-[240px] max-w-[360px] flex-1 gap-2 rounded-sm border border-line-2 bg-paper px-3 py-[10.5px]"
        >
          <Input
            variant="plain"
            aria-label="Search employees"
            placeholder="Search name, code, phone…"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            className="!py-0"
          />
        </Stack>
        <Box className="flex-1" />
        {access.create ? (
          <Button
            type="button"
            onClick={() => {
              setError(null);
              setEditing("new");
            }}
          >
            Add Employee
          </Button>
        ) : null}
      </Stack>

      <Box className="mb-[22px] grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-4">
        <Stat
          label="Team size"
          value={String(employees.length)}
          hint={`${active} active · ${employees.length - active} inactive`}
        />
        <Stat label="Monthly payroll" value={inr(payroll)} hint={`${inr(payroll * 12)}/yr`} />
        <Stat label="Avg salary" value={inr(average)} hint="per active staff" />
        <Stat
          label="Documents on file"
          value={String(documents.total)}
          hint={`${documents.missing} staff with none`}
        />
        <Stat
          label="Full-time"
          value={String(employmentCount(employees, "Full-time"))}
          hint={`${employmentCount(employees, "Part-time")} PT · ${employmentCount(employees, "Contract")} contract`}
        />
        <Stat label="Positions" value={String(byPosition.length)} hint="roles across team" />
      </Box>

      <Box className="mb-4 rounded-md border border-line bg-paper shadow-sm">
        <Stack
          direction="row"
          align="center"
          justify="between"
          className="border-b border-line px-[18px] py-[15px]"
        >
          <Heading level={3} className="text-base">
            Team composition
          </Heading>
          <Text className="text-13 text-muted">by role</Text>
        </Stack>
        <Box className="p-[18px]">
          {byPosition.map(([role, count]) => (
            <Stack key={role} className="mb-[9px] gap-1">
              <Stack direction="row" justify="between">
                <Text className="text-13">{role}</Text>
                <Text className="text-13 font-bold">{count}</Text>
              </Stack>
              <Box className="h-[7px] overflow-hidden rounded-[5px] bg-wash">
                <Box
                  className="h-full bg-mid"
                  style={{ width: `${barPercent(count, positionMax)}%` }}
                />
              </Box>
            </Stack>
          ))}
        </Box>
      </Box>

      <DataTable
        rows={rows}
        rowKey={(employee) => employee.id}
        empty="No employees match this filter. Add your first team member."
        onRowActivate={(employee) => {
          setError(null);
          setEditing(employee);
        }}
        columns={[
          {
            key: "id",
            header: "Code",
            cellClassName: "font-bold",
            render: (employee) => employee.id,
          },
          {
            key: "name",
            header: "Employee",
            cellClassName: "font-bold",
            render: (employee) => employee.name,
          },
          {
            key: "position",
            header: "Position",
            render: (employee) => (
              <>
                {employee.position}
                {employee.department ? (
                  <Text as="span" variant="muted">
                    {" "}
                    · {employee.department}
                  </Text>
                ) : null}
              </>
            ),
          },
          {
            key: "phone",
            header: "Phone",
            render: (employee) => displayPhone(employee.phone),
          },
          {
            key: "joined",
            header: "Joined",
            render: (employee) => (
              <>
                {formatDayText(employee.joinedOn || "")}
                <Text variant="caption">{employeeTenure(employee.joinedOn || "", now)}</Text>
              </>
            ),
          },
          {
            key: "salary",
            header: "Salary / mo",
            align: "right",
            cellClassName: "font-extrabold whitespace-nowrap tabular-nums",
            render: (employee) => inr(employee.salary),
          },
          {
            key: "docs",
            header: "Docs",
            render: (employee) => employee.documents.length || "—",
          },
          {
            key: "status",
            header: "Status",
            render: (employee) => (employee.status === "active" ? "Active" : "Inactive"),
          },
          {
            key: "idCard",
            header: "ID card",
            render: (employee) => (
              <Button type="button" variant="ghost" size="sm" onClick={() => setIdCardOf(employee)}>
                ID card
              </Button>
            ),
          },
        ]}
      />

      {editing ? (
        <EmployeeForm
          employee={editing === "new" ? null : editing}
          access={access}
          saving={saveState.status === "loading"}
          error={error}
          onClose={() => setEditing(null)}
          onSave={(draft, photo, removePhoto, pending) =>
            void save(draft, photo, removePhoto, pending)
          }
          onIdCard={
            editing === "new"
              ? undefined
              : () => {
                  setIdCardOf(editing);
                  setEditing(null);
                }
          }
        />
      ) : null}
      {idCardOf && workplace ? (
        <EmployeeIdCard
          employee={idCardOf}
          workplace={workplace}
          onClose={() => setIdCardOf(null)}
        />
      ) : null}
    </Box>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Stack className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper px-[18px] py-4 shadow-sm">
      <Text variant="label" className="mt-3 break-words uppercase">
        {label}
      </Text>
      <FitText className="text-2xl font-extrabold text-dark">{value}</FitText>
      <CardLine className="mt-auto border-t border-line pt-[9px] text-xs text-muted">
        {hint}
      </CardLine>
    </Stack>
  );
}
