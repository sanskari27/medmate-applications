import { useState } from "react";
import { Button, type DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import {
  formatWhen,
  partnerLabel,
  riderName,
  statusLabel,
  statusTone,
  type RiderFilter,
  type RiderSummary,
} from "@/libs/utils/riders/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchRiders, selectRiders } from "@/store/slices/riders";
import { RiderWorkRatesCard } from "./components/RiderWorkRatesCard/RiderWorkRatesCard";

const PAGE_SIZE = 25;

type Status = RiderFilter | "all";

const TABS: { value: Status; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "approved", label: "Approved" },
  { value: "rejected", label: "Rejected" },
  { value: "incomplete", label: "Incomplete" },
  { value: "bank_hold", label: "Bank changes" },
  { value: "all", label: "All" },
];

const EMPTY_BODY = "Submitted rider profiles show up here while a decision is still open.";

function columns(queue: boolean, held: boolean): DataTableColumn<RiderSummary>[] {
  const age: DataTableColumn<RiderSummary> = {
    key: "age",
    header: "Waiting for",
    render: (row) => <Age since={held ? row.bankChangedAt : row.submittedAt} />,
  };
  return [
    {
      key: "rider",
      header: "Rider",
      render: (row) => (
        <RecordLink to={`/riders/${row.accountId}`}>{riderName(row.name)}</RecordLink>
      ),
    },
    {
      key: "phone",
      header: "Phone",
      cellClassName: "whitespace-nowrap",
      render: (row) => row.phone,
    },
    { key: "partner", header: "Partner", render: (row) => partnerLabel(row.partnerType) },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusPill
          tone={statusTone(row.verificationStatus)}
          label={statusLabel(row.verificationStatus)}
        />
      ),
    },
    {
      key: "orders",
      header: "Orders",
      align: "right",
      cellClassName: "whitespace-nowrap tabular-nums",
      render: (row) => row.completedOrders,
    },
    ...(queue ? [age] : []),
    {
      key: "since",
      header: held ? "Bank details changed" : "Submitted",
      cellClassName: "whitespace-nowrap",
      render: (row) => {
        const at = held ? row.bankChangedAt : row.submittedAt;
        return at ? <time dateTime={at}>{formatWhen(at)}</time> : "—";
      },
    },
  ];
}

export function RidersPage() {
  const reviewer = useCan()("riders:act");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectRiders);
  const view = useListView({ status: "all" as Status }, ["status"]);
  const { status } = view.filters;
  const query = {
    page: view.page,
    size: PAGE_SIZE,
    status: status === "all" ? undefined : status,
  };
  const held = status === "bank_hold";
  const queue = held || status === "pending";
  // null: never opened. After that only hidden, so that typed rates are not lost.
  const [rates, setRates] = useState<boolean | null>(null);
  const reload = useLoad(
    () => dispatch(fetchRiders(query)),
    query,
    queue ? QUEUE_REFRESH : undefined,
  );

  return (
    <Page
      title="Riders"
      sub={
        reviewer
          ? "Review delivery partners and MedMate riders before they can go online"
          : "Open a rider to see where their money goes"
      }
      actions={
        <Button
          type="button"
          variant="line"
          aria-expanded={rates === true}
          onClick={() => setRates(!rates)}
        >
          Partner pay rates
        </Button>
      }
    >
      {rates === null ? null : (
        <div hidden={!rates}>
          <RiderWorkRatesCard />
        </div>
      )}
      <ListTable
        noun={["rider", "riders"]}
        state={list}
        arg={query}
        rows={(data) => data.riders}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns(queue, held)}
        rowKey={(row) => row.accountId}
        rowTo={(row) => `/riders/${row.accountId}`}
        failed="Could not load riders"
        empty={{
          title: queue
            ? "No rider is waiting"
            : status === "all"
              ? "No riders yet"
              : "No riders here",
          body: EMPTY_BODY,
        }}
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Rider status"
            value={status}
            options={TABS}
            onChange={(next) => view.set({ status: next })}
          />
        }
      />
    </Page>
  );
}
