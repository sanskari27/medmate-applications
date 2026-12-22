import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { patientSet } from "@/store/slices/billing";
import { EmptyState } from "@/components/molecules/EmptyState";
import { FilterBar, FilterSelect, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";

import { Button, DataTable, LoadingState, Stack, Text } from "@medmate/ui";
import {
  hashTone,
  NameCell,
  TonePill,
  type PillTone,
} from "@/components/molecules/TonePill/TonePill";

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
  loadPatients,
  readPatientDetail,
  selectPatientDetail,
  selectPatientRows,
  selectPatients,
} from "@/store/slices/patients";
import { rupee, segmentLabel, visitDate } from "@/screens/patients/model/patientsView";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";

function segmentTone(segment: string): PillTone {
  if (segment === "high-value") return "green";
  if (segment === "lapsed") return "amber";
  if (segment === "new") return "blue";
  if (segment === "credit") return "rose";
  if (segment === "regular") return "gray";
  if (segment === "chronic") return "teal";
  return hashTone(segment);
}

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
  const list = asyncView(useAppSelector(selectPatients));
  const detail = asyncView(useAppSelector(selectPatientDetail));
  useEffect(() => {
    void dispatch(loadPatients({ page: register.page, q: needle, sort, segment }));
  }, [dispatch, register.page, needle, sort, segment]);
  useEffect(() => {
    if (!phone) return;
    void dispatch(readPatientDetail(phone));
  }, [dispatch, phone]);
  const summary = list.data?.summary;
  const aging = list.data?.aging ?? [];
  const rows = useAppSelector(selectPatientRows);
  usePageExport(
    canUpdate
      ? {
          run: () =>
            saveServerCsv(
              "customers.csv",
              withQuery("/pharmacy/patients/export", {
                q: needle || undefined,
                sort,
                segment: segment !== "all" ? segment : undefined,
              }),
            ),
        }
      : null,
  );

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

  return (
    <Stack gap={3}>
      <StatStrip
        items={[
          { label: "Customers", value: String(summary?.named ?? 0), hint: "Named on a bill" },
          {
            label: "Lifetime sales",
            value: rupee(summary?.lifetimeSales),
            hint: "All billed payables",
          },
          {
            label: "Repeat customers",
            value: String(summary?.repeat ?? 0),
            hint: "More than one order",
          },
          {
            label: "Credit outstanding",
            value: rupee(summary?.creditOutstanding),
            hint: "Still on khata",
          },
          {
            label: "Active (30d)",
            value: String(summary?.active30 ?? 0),
            hint: "Visited in 30 days",
          },
          { label: "At-risk", value: String(summary?.atRisk ?? 0), hint: "Quiet for 60 days" },
        ]}
      />
      {aging.length > 0 ? (
        <StatStrip
          items={aging.map((bucket) => ({
            key: bucket.key,
            label: bucket.label,
            value: rupee(bucket.amount),
            hint: `${bucket.count} ${bucket.count === 1 ? "bill" : "bills"}`,
          }))}
        />
      ) : null}
      <FilterBar label="Customer filters">
        <SearchField
          label="Search customers"
          placeholder="Search name or phone"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
        <FilterSelect
          aria-label="Sort"
          value={sort}
          onChange={(event) => register.setQuery({ sort: event.target.value })}
        >
          <option value="spent">Lifetime</option>
          <option value="orders">Orders</option>
          <option value="recent">Recent</option>
        </FilterSelect>
        <FilterSelect
          aria-label="Segment"
          value={segment}
          onChange={(event) => register.setQuery({ segment: event.target.value })}
        >
          <option value="all">All segments</option>
          <option value="high-value">High value</option>
          <option value="lapsed">Lapsed / at-risk</option>
          <option value="new">New</option>
          <option value="credit">On credit</option>
          <option value="regular">Regular</option>
        </FilterSelect>
      </FilterBar>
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
                render: (row) => (
                  <NameCell
                    title={
                      <Stack direction="row" align="center" className="gap-1.5">
                        {row.name}
                        {row.rx ? <TonePill tone="rose">Rx</TonePill> : null}
                      </Stack>
                    }
                    subtitle={displayPhone(row.phone)}
                  />
                ),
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
                render: (row) => (
                  <NameCell
                    title={visitDate(row.lastAt)}
                    subtitle={row.daysSince > 0 ? `${row.daysSince}d ago` : undefined}
                  />
                ),
              },
              {
                key: "segment",
                header: "Segment",
                render: (row) => (
                  <Stack direction="row" wrap className="gap-1.5">
                    {row.segments.map((segment) => (
                      <TonePill key={segment} tone={segmentTone(segment)}>
                        {segmentLabel(segment)}
                      </TonePill>
                    ))}
                  </Stack>
                ),
              },
              {
                key: "credit",
                header: "Credit due",
                align: "right",
                cellClassName: "whitespace-nowrap tabular-nums",
                render: (row) =>
                  Number(row.creditOutstanding) > 0 ? (
                    <TonePill tone="rose">{rupee(row.creditOutstanding)}</TonePill>
                  ) : (
                    <Text className="text-muted">{rupee(row.creditOutstanding)}</Text>
                  ),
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
