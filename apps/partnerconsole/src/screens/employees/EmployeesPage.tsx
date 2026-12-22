import { useEffect, useState } from "react";
import { Box, Button, DataTable, Heading, Stack, Text } from "@medmate/ui";

import { FilterBar, FilterSelect, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { TonePill, NameCell, hashTone } from "@/components/molecules/TonePill/TonePill";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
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
      {access.create ? (
        <PageActions>
          <Button
            type="button"
            onClick={() => {
              setError(null);
              setEditing("new");
            }}
          >
            Add Employee
          </Button>
        </PageActions>
      ) : null}
      <StatStrip
        items={[
          {
            label: "Team size",
            value: String(employees.length),
            hint: `${active} active · ${employees.length - active} inactive`,
          },
          { label: "Monthly payroll", value: inr(payroll), hint: `${inr(payroll * 12)}/yr` },
          { label: "Avg salary", value: inr(average), hint: "per active staff" },
          {
            label: "Documents on file",
            value: String(documents.total),
            hint: `${documents.missing} staff with none`,
          },
          {
            label: "Full-time",
            value: String(employmentCount(employees, "Full-time")),
            hint: `${employmentCount(employees, "Part-time")} PT · ${employmentCount(employees, "Contract")} contract`,
          },
          { label: "Positions", value: String(byPosition.length), hint: "roles across team" },
        ]}
      />
      <FilterBar label="Team filters">
        <SearchField
          label="Search employees"
          placeholder="Search name, code, phone…"
          value={query}
          onChange={setQuery}
        />
        <FilterSelect
          aria-label="Position"
          className="w-[170px]"
          value={position}
          onChange={(event) => setPosition(event.target.value)}
        >
          <option value="all">All positions</option>
          {POSITIONS.map((item) => (
            <option key={item} value={item}>
              {item}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect
          aria-label="Status"
          className="w-[130px]"
          value={status}
          onChange={(event) => setStatus(event.target.value)}
        >
          <option value="all">All status</option>
          <option value="active">Active</option>
          <option value="inactive">Inactive</option>
        </FilterSelect>
      </FilterBar>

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
            key: "name",
            header: "Employee",
            render: (employee) => <NameCell title={employee.name} subtitle={employee.id} />,
          },
          {
            key: "position",
            header: "Position",
            render: (employee) => (
              <Box>
                <TonePill tone={hashTone(employee.position)}>{employee.position}</TonePill>
                {employee.department ? (
                  <Text className="text-xs text-muted">{employee.department}</Text>
                ) : null}
              </Box>
            ),
          },
          {
            key: "employment",
            header: "Employment",
            render: (employee) => (
              <TonePill tone={hashTone(employee.employment)}>{employee.employment}</TonePill>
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
            render: (employee) =>
              employee.documents.length === 0 ? (
                <TonePill tone="amber">Missing</TonePill>
              ) : (
                <TonePill tone="gray">{employee.documents.length}</TonePill>
              ),
          },
          {
            key: "status",
            header: "Status",
            render: (employee) => (
              <TonePill tone={employee.status === "active" ? "green" : "gray"} dot>
                {employee.status === "active" ? "Active" : "Inactive"}
              </TonePill>
            ),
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
