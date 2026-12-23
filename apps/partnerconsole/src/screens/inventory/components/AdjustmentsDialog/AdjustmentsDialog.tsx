import { useEffect, useState } from "react";
import { Button, DataTable, Heading, Modal, Stack, Text } from "@medmate/ui";
import { PageBar } from "@/components/molecules/PageBar";
import { NameCell } from "@/components/molecules/TonePill/TonePill";
import { asyncView } from "@/libs/types/asyncState";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";
import { ADJUST_REASONS, type StockAdjustment } from "@/libs/utils/inventoryUtils/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { loadAdjustments, selectAdjustments } from "@/store/slices/inventory";

const SIZE = 25;

export function AdjustmentsDialog({ onClose }: { onClose: () => void }) {
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectAdjustments));
  const [page, setPage] = useState(1);
  const [only, setOnly] = useState<string | null>(null);
  useEffect(() => {
    void dispatch(loadAdjustments({ page, size: SIZE, productId: only ?? undefined }));
  }, [dispatch, only, page]);

  function show(productId: string | null) {
    setOnly(productId);
    setPage(1);
  }

  return (
    <Modal label="Past stock adjustments" onClose={onClose} panelClassName="max-w-[960px]">
      <Stack gap={3} className="overflow-auto p-5">
        <Stack direction="row" align="center" justify="between" gap={2}>
          <Heading level={3}>Past stock adjustments</Heading>
          <Stack direction="row" gap={2}>
            {only ? (
              <Button type="button" variant="ghost" size="sm" onClick={() => show(null)}>
                Show all medicines
              </Button>
            ) : null}
            <Button type="button" variant="secondary" size="sm" onClick={onClose}>
              Close
            </Button>
          </Stack>
        </Stack>
        {list.isError ? (
          <Text className="text-13 font-bold text-rose" role="alert">
            {problemMessage(list.error, "Could not load past adjustments")}
          </Text>
        ) : null}
        {list.isLoading ? (
          <Text className="text-13 text-muted">Loading past adjustments</Text>
        ) : null}
        {list.data ? (
          <>
            <DataTable
              rows={list.data.adjustments}
              rowKey={(row) => `${row.code} ${row.productId} ${row.batchNo}`}
              empty="No stock adjustments yet."
              columns={[
                {
                  key: "at",
                  header: "When",
                  render: (row) => <NameCell title={displayDateTime(row.at)} subtitle={row.code} />,
                },
                {
                  key: "medicine",
                  header: "Medicine",
                  render: (row) => (
                    <NameCell
                      title={
                        <Button
                          type="button"
                          variant="link"
                          aria-label={`Show only ${row.name}`}
                          onClick={() => show(row.productId)}
                        >
                          {row.name}
                        </Button>
                      }
                      subtitle={`Batch ${row.batchNo}`}
                    />
                  ),
                },
                {
                  key: "reason",
                  header: "Reason",
                  render: (row) => (
                    <NameCell
                      title={ADJUST_REASONS.find((reason) => reason.id === row.reason)!.label}
                      subtitle={row.note}
                    />
                  ),
                },
                { key: "change", header: "Change", render: changeText },
              ]}
            />
            <PageBar page={page} size={SIZE} total={list.data.total} onPage={setPage} />
          </>
        ) : null}
      </Stack>
    </Modal>
  );
}

function changeText(row: StockAdjustment) {
  const parts: string[] = [];
  function add(label: string, before: string | number, after: string | number) {
    if (before !== after) parts.push(`${label} ${before} to ${after}`);
  }
  add("packs", row.qtyBefore, row.qtyAfter);
  add("loose", row.looseBefore, row.looseAfter);
  // Opening stock has no earlier batch to compare.
  if (row.reason !== "opening") {
    add("expiry", row.expiryBefore!, row.expiryAfter);
    add("rate", inr(row.rateBefore!), inr(row.rateAfter));
    add("MRP", inr(row.mrpBefore!), inr(row.mrpAfter));
    add("GST", row.gstBefore == null ? "not set" : `${row.gstBefore}%`, `${row.gstAfter}%`);
  }
  const text = parts.join(", ");
  return text ? text[0]!.toUpperCase() + text.slice(1) : "No change";
}
