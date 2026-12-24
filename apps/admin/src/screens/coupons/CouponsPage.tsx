import { useState } from "react";
import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { argKey } from "@/libs/types/asyncState";
import {
  discountLabel,
  toFormData,
  usesLabel,
  windowLabel,
  type CouponDraft,
  type CouponSummary,
} from "@/libs/utils/coupons/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { apiFileUrl } from "@/services/api";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import {
  fetchCoupon,
  fetchCoupons,
  saveCoupon,
  selectCoupon,
  selectCoupons,
} from "@/store/slices/coupons";
import { CouponDialog } from "./components/CouponDialog";

const PAGE_SIZE = 25;

export function CouponsPage() {
  const editor = useCan()("coupons:act");
  const dispatch = useAppDispatch();
  const coupons = useAppSelector(selectCoupons);
  const detail = useAppSelector(selectCoupon);
  const view = useListView({});
  const query = { page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchCoupons(query)), query);
  const [editing, setEditing] = useState<"new" | string | null>(null);
  const id = editing === "new" ? null : editing;
  // What the store held when the form was opened. The form copies its values once, so it waits
  // for the server: with old values, "Save" could switch a paused coupon on again.
  const [kept, setKept] = useState(detail.data);
  // A save that switches a live coupon off asks first.
  const [switchingOff, setSwitchingOff] = useState<CouponDraft | null>(null);
  const { busy, error, notice, run, clear } = useAction("Could not save this coupon");
  const fresh = id && detail.key === argKey(id) && detail.data !== kept ? detail.data : null;
  const current = fresh?.coupon ?? null;
  const openDialog = editing === "new" || fresh !== null;

  function open(next: "new" | string) {
    clear();
    setKept(detail.data);
    setEditing(next);
    if (next !== "new") void dispatch(fetchCoupon(next));
  }

  function close() {
    setSwitchingOff(null);
    setEditing(null);
  }

  async function save(draft: CouponDraft) {
    const saved = await run(
      () => dispatch(saveCoupon({ id: id ?? undefined, body: toFormData(draft) })).unwrap(),
      "The coupon is saved.",
    );
    if (saved) close();
  }

  const columns: DataTableColumn<CouponSummary>[] = [
    {
      key: "coupon",
      header: "Coupon",
      render: (row) => (
        <span className="flex items-center gap-3">
          <img
            src={apiFileUrl(row.banner.url)}
            alt=""
            width={80}
            height={48}
            className="h-12 w-20 shrink-0 rounded-sm object-cover"
          />
          <span className="min-w-0">
            <Text as="span" className="block font-semibold text-ink">
              {row.title}
            </Text>
            <span className="block text-[12.5px] text-muted">{row.code}</span>
          </span>
        </span>
      ),
    },
    { key: "discount", header: "Discount", render: (row) => discountLabel(row) },
    {
      key: "window",
      header: "Valid",
      cellClassName: "min-w-[180px]",
      render: (row) => windowLabel(row.startsAt, row.endsAt),
    },
    {
      key: "uses",
      header: "Uses",
      align: "right",
      cellClassName: "whitespace-nowrap tabular-nums",
      render: (row) => usesLabel(row.redemptions, row.maxRedemptions),
    },
    {
      key: "pharmacies",
      header: "Pharmacies",
      render: (row) =>
        row.pharmacyScope === "all" ? "All pharmacies" : `${row.pharmacyCount} pharmacies`,
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusPill tone={row.active ? "good" : "quiet"} label={row.active ? "Active" : "Paused"} />
      ),
    },
  ];
  if (editor) {
    columns.push({
      key: "actions",
      header: <span className="sr-only">Actions</span>,
      align: "right",
      render: (row) => (
        <Button
          type="button"
          variant="ghost"
          size="sm"
          aria-label={`Edit ${row.title}`}
          onClick={() => open(row.id)}
        >
          Edit
        </Button>
      ),
    });
  }

  return (
    <Page
      title="Coupons"
      sub="Discounts that customers can use on an order."
      notice={notice}
      error={
        id && detail.status === "failed"
          ? problemMessage(detail.error, "Could not load this coupon")
          : null
      }
      actions={editor ? <Button onClick={() => open("new")}>Add coupon</Button> : null}
    >
      {id && detail.status === "loading" && !openDialog ? (
        <Notice tone="info">
          <span role="status">Loading coupon</span>
        </Notice>
      ) : null}
      <ListTable
        noun={["coupon", "coupons"]}
        state={coupons}
        arg={query}
        rows={(data) => data.coupons ?? []}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        failed="Could not load coupons"
        empty={{ title: "No coupons yet", body: "A coupon that you add shows here." }}
        onRefresh={reload}
      />
      {openDialog ? (
        <CouponDialog
          key={editing}
          coupon={current}
          saving={busy}
          error={switchingOff ? null : error}
          onClose={close}
          onSave={(draft) => {
            if (current?.active && !draft.active) {
              clear();
              setSwitchingOff(draft);
            } else void save(draft);
          }}
        />
      ) : null}
      {switchingOff ? (
        <ActionDialog
          title={`Switch off ${current!.code}?`}
          confirm="Switch off coupon"
          tone="danger"
          busy={busy}
          error={error}
          onConfirm={() => void save(switchingOff)}
          onClose={() => {
            clear();
            setSwitchingOff(null);
          }}
        >
          <Text>
            Customers can no longer use {current!.title} ({current!.code}). Your other changes are
            saved too. You can switch it on again later.
          </Text>
        </ActionDialog>
      ) : null}
    </Page>
  );
}
