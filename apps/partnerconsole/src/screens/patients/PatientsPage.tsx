import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { patientSet } from "@/store/slices/billing";
import { EmptyState } from "@/components/molecules/EmptyState";

import {
  Box,
  Button,
  CardLine,
  DataTable,
  FilterField,
  FitText,
  Input,
  LoadingState,
  Select,
  Stack,
  Text,
} from "@medmate/ui";
import { FilterBar, FilterRange } from "@/components/organisms/FilterBar";

import { IconCredit, IconHistory, IconReceipt } from "@/components/atoms/Icon";

import { displayPhone } from "@/libs/utils/phoneUtils";
import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { CreditDialog } from "./components/CreditDialog";
import {
  canUpdatePatients,
  type PatientRow,
  type PatientSegment,
  type PatientSort,
} from "@/libs/utils/patientsUtils/model";
import {
  exportPatientsRequest,
  loadPatients,
  readPatientDetail,
  selectPatientDetail,
  selectPatientRows,
  selectPatients,
} from "@/store/slices/patients";
import { download, rupee, segmentLabel, visitDate } from "@/screens/patients/model/patientsView";

export function PatientsPage() {
  const { session } = useAuthState();
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const canUpdate = canUpdatePatients(session?.account.pharmacyRole, session?.account.permissions);
  const register = useRegisterQuery();
  const sorts: PatientSort[] = ["spent", "orders", "recent"];
  const segments: PatientSegment[] = ["all", "high-value", "lapsed", "new", "credit", "regular"];
  const sort: PatientSort = sorts.includes(register.get("sort") as PatientSort)
    ? (register.get("sort") as PatientSort)
    : "spent";
  const segment: PatientSegment = segments.includes(register.get("segment") as PatientSegment)
    ? (register.get("segment") as PatientSegment)
    : "all";
  const [phone, setPhone] = useState<string | null>(null);
  const [creditOpen, setCreditOpen] = useState(false);
  const needle = useDebounced(register.q.trim());
  const credit = register.get("credit");
  const rx = register.get("rx");
  const chronic = register.get("chronic");
  const tier = register.get("tier");
  const lastVisit = register.get("lastVisit");
  const minSpent = register.get("minSpent");
  const maxSpent = register.get("maxSpent");
  const minOrders = register.get("minOrders");
  const maxOrders = register.get("maxOrders");
  const list = asyncView(useAppSelector(selectPatients));
  const detail = asyncView(useAppSelector(selectPatientDetail));
  useEffect(() => {
    void dispatch(
      loadPatients({
        page: register.page,
        q: needle,
        sort,
        segment,
        credit: credit || undefined,
        rx: rx || undefined,
        chronic: chronic || undefined,
        tier: tier || undefined,
        lastVisit: lastVisit || undefined,
        minSpent: minSpent || undefined,
        maxSpent: maxSpent || undefined,
        minOrders: minOrders || undefined,
        maxOrders: maxOrders || undefined,
      }),
    );
  }, [
    dispatch,
    register.page,
    needle,
    sort,
    segment,
    credit,
    rx,
    chronic,
    tier,
    lastVisit,
    minSpent,
    maxSpent,
    minOrders,
    maxOrders,
  ]);
  useEffect(() => {
    if (!phone) return;
    void dispatch(readPatientDetail(phone));
  }, [dispatch, phone]);
  const summary = list.data?.summary;
  const rows = useAppSelector(selectPatientRows);

  function openHistory(row: PatientRow) {
    navigate(`/sales?q=${encodeURIComponent(row.phone)}`);
  }

  function openBill(row: PatientRow) {
    dispatch(patientSet({ name: row.name, phone: row.phone }));
    navigate("/billing");
  }

  function openCredit(row: PatientRow) {
    setPhone(row.phone);
    setCreditOpen(true);
  }

  async function downloadExport() {
    const csv = await dispatch(exportPatientsRequest({ q: needle, sort, segment })).unwrap();
    download("customers.csv", csv, "text/csv");
  }

  return (
    <Stack gap={3}>
      <Box className="grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,220px),1fr))] gap-4">
        <Stat label="Customers" value={String(summary?.named ?? 0)} hint="Named on a bill" />
        <Stat
          label="Lifetime sales"
          value={rupee(summary?.lifetimeSales)}
          hint="All billed payables"
        />
        <Stat
          label="Repeat customers"
          value={String(summary?.repeat ?? 0)}
          hint="More than one order"
        />
        <Stat
          label="Credit outstanding"
          value={rupee(summary?.creditOutstanding)}
          hint="Still on khata"
        />
        <Stat
          label="Active (30d)"
          value={String(summary?.active30 ?? 0)}
          hint="Visited in 30 days"
        />
        <Stat label="At-risk" value={String(summary?.atRisk ?? 0)} hint="Quiet for 60 days" />
        {(list.data?.aging ?? []).map((bucket) => (
          <Stat
            key={bucket.key}
            label={bucket.label}
            value={rupee(bucket.amount)}
            hint={`${bucket.count} ${bucket.count === 1 ? "bill" : "bills"}`}
          />
        ))}
      </Box>
      <FilterBar
        search={
          <FilterField label="Search" className="w-[260px]">
            <Input
              aria-label="Search customers"
              placeholder="Search name or phone"
              value={register.q}
              onChange={(event) => register.setQuery({ q: event.target.value })}
            />
          </FilterField>
        }
        primary={
          <>
            <FilterField label="Sort">
              <Select
                aria-label="Sort"
                value={sort}
                onChange={(event) => register.setQuery({ sort: event.target.value })}
                className="min-w-[140px]"
              >
                <option value="spent">Lifetime</option>
                <option value="orders">Orders</option>
                <option value="recent">Recent</option>
              </Select>
            </FilterField>
            <FilterField label="Segment">
              <Select
                aria-label="Segment"
                value={segment}
                onChange={(event) => register.setQuery({ segment: event.target.value })}
                className="min-w-[160px]"
              >
                <option value="all">All</option>
                <option value="high-value">High value</option>
                <option value="lapsed">Lapsed / at-risk</option>
                <option value="new">New</option>
                <option value="credit">On credit</option>
                <option value="regular">Regular</option>
              </Select>
            </FilterField>
          </>
        }
        extraCount={
          [
            register.get("sort") && register.get("sort") !== "spent" ? "sort" : "",
            credit,
            rx,
            chronic,
            tier,
            lastVisit,
            minSpent,
            maxSpent,
            minOrders,
            maxOrders,
          ].filter(Boolean).length
        }
        extra={
          <>
            <FilterField label="Credit">
              <Select
                aria-label="Credit"
                value={credit}
                onChange={(event) => register.setQuery({ credit: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="due">Due</option>
                <option value="clear">Clear</option>
              </Select>
            </FilterField>
            <FilterField label="Rx">
              <Select
                aria-label="Rx"
                value={rx}
                onChange={(event) => register.setQuery({ rx: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="yes">Yes</option>
                <option value="no">No</option>
              </Select>
            </FilterField>
            <FilterField label="Chronic">
              <Select
                aria-label="Chronic"
                value={chronic}
                onChange={(event) => register.setQuery({ chronic: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="yes">Yes</option>
                <option value="no">No</option>
              </Select>
            </FilterField>
            <FilterField label="Last visit (days)">
              <Select
                aria-label="Last visit"
                value={lastVisit}
                onChange={(event) => register.setQuery({ lastVisit: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="7">7</option>
                <option value="30">30</option>
                <option value="90">90</option>
                <option value="365">365</option>
              </Select>
            </FilterField>
            <FilterRange
              label="Lifetime spent"
              min={minSpent}
              max={maxSpent}
              minLabel="Min spent"
              maxLabel="Max spent"
              onMin={(value) => register.setQuery({ minSpent: value || null })}
              onMax={(value) => register.setQuery({ maxSpent: value || null })}
            />
            <FilterRange
              label="Orders"
              min={minOrders}
              max={maxOrders}
              minLabel="Min orders"
              maxLabel="Max orders"
              onMin={(value) => register.setQuery({ minOrders: value || null })}
              onMax={(value) => register.setQuery({ maxOrders: value || null })}
            />
          </>
        }
        chips={[]}
        actions={
          canUpdate ? (
            <Button type="button" variant="secondary" onClick={() => void downloadExport()}>
              CSV
            </Button>
          ) : null
        }
      />
      {list.isError ? (
        <Text className="text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load customers")}
        </Text>
      ) : null}
      {list.isLoading || (list.isFetching && rows.length === 0) ? (
        <LoadingState label="Loading customers" />
      ) : list.isError ? null : rows.length === 0 ? (
        <Stack gap={2}>
          <EmptyState
            compact
            title={register.q.trim() ? "No customers match your search." : "No customers yet."}
          />
          {register.q.replace(/\D/g, "").length === 10 ? (
            <Button variant="link" asChild>
              <Link to={`/sales?q=${encodeURIComponent(register.q.replace(/\D/g, ""))}`}>
                Find this phone in sales
              </Link>
            </Button>
          ) : null}
        </Stack>
      ) : (
        <>
          <DataTable
            rows={rows}
            rowKey={(row) => row.phone}
            onRowActivate={openCredit}
            columns={[
              {
                key: "patient",
                header: "Customer",
                render: (row) => row.name,
              },
              {
                key: "phone",
                header: "Phone",
                render: (row) => displayPhone(row.phone),
              },
              {
                key: "orders",
                header: "Orders",
                render: (row) => row.orders,
              },
              {
                key: "lifetime",
                header: "Lifetime",
                align: "right",
                cellClassName: "whitespace-nowrap tabular-nums",
                render: (row) => rupee(row.spent),
              },
              {
                key: "last",
                header: "Last visit",
                render: (row) => visitDate(row.lastAt),
              },
              {
                key: "segment",
                header: "Segment",
                render: (row) => row.segments.map(segmentLabel).join(", "),
              },
              {
                key: "credit",
                header: "Credit due",
                align: "right",
                cellClassName: "whitespace-nowrap tabular-nums",
                render: (row) => rupee(row.creditOutstanding),
              },
              {
                key: "actions",
                header: "Actions",
                align: "right",
                render: (row) => (
                  <Stack direction="row" gap={1} justify="end">
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      aria-label={`History for ${row.name}`}
                      onClick={() => openHistory(row)}
                    >
                      <IconHistory size={16} />
                    </Button>
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      aria-label={`Credit for ${row.name}`}
                      onClick={() => openCredit(row)}
                    >
                      <IconCredit size={16} />
                    </Button>
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      aria-label={`Bill for ${row.name}`}
                      onClick={() => openBill(row)}
                    >
                      <IconReceipt size={16} />
                    </Button>
                  </Stack>
                ),
              },
            ]}
          />
          <PageBar
            page={list.data?.page ?? register.page}
            size={list.data?.size ?? 25}
            total={list.data?.total ?? 0}
            onPage={(next) => register.setQuery({ page: next })}
          />
        </>
      )}

      {creditOpen && phone && detail.data?.patient ? (
        <CreditDialog
          canUpdate={canUpdate}
          patient={detail.data.patient}
          onClose={() => setCreditOpen(false)}
        />
      ) : null}
    </Stack>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-5 shadow-sm">
      <CardLine className="text-sm font-bold text-muted uppercase">{label}</CardLine>
      <FitText className="mt-1 text-2xl leading-tight font-bold text-dark" title={value}>
        {value}
      </FitText>
      <CardLine className="mt-1 text-sm text-muted">{hint}</CardLine>
    </Box>
  );
}
