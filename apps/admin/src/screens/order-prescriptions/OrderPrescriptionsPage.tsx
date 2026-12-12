import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  fetchOrderPrescriptions,
  selectOrderPrescriptions,
} from "@/store/slices/orderPrescriptions";
import { Link } from "react-router-dom";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { IconReceipt } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import {
  deliveryLabel,
  filterLabel,
  formatWhen,
  money,
  paymentLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/orderPrescriptions/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { OrderPrescriptionFilter, StaffOrder } from "@/libs/types/orderPrescriptions";

const FILTERS: OrderPrescriptionFilter[] = ["pending", "forwarded", "rejected", "all"];

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-[11px] font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function customerLabel(row: StaffOrder) {
  return row.customer?.phone ?? row.address?.receiverPhone ?? "Unknown customer";
}

function customerName(row: StaffOrder) {
  return row.customer?.displayName ?? row.address?.receiverName ?? null;
}

export function OrderPrescriptionsPage() {
  const [status, setStatus] = useState<OrderPrescriptionFilter>("pending");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectOrderPrescriptions);
  useEffect(() => {
    void dispatch(fetchOrderPrescriptions(status));
  }, [dispatch, status]);
  const orders = list.data?.orders ?? [];

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Order prescriptions</Heading>
        <Text className="text-[13px] text-muted">
          Review prescriptions on placed orders before forwarding to pharmacies
        </Text>
      </Box>
      <div
        className="mb-4 flex flex-wrap gap-2"
        role="group"
        aria-label="Order prescription status"
      >
        {FILTERS.map((filter) => (
          <button
            key={filter}
            type="button"
            aria-pressed={status === filter}
            className={
              status === filter
                ? "rounded-full bg-mid px-3 py-1.5 text-[12.5px] font-bold text-white"
                : "rounded-full border border-line bg-paper px-3 py-1.5 text-[12.5px] font-bold text-ink-2"
            }
            onClick={() => setStatus(filter)}
          >
            {filterLabel(filter)}
          </button>
        ))}
      </div>

      {list.status === "failed" ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load order prescriptions")}
        </Text>
      ) : null}

      {awaitingData(list) && !list.data ? (
        <Text className="text-[13.5px] text-muted">Loading order prescriptions</Text>
      ) : (
        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          {orders.length === 0 && list.status !== "failed" ? (
            <Box className="px-6 py-12 text-center">
              <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                <IconReceipt size={22} />
              </Box>
              <Text className="text-[15px] font-bold text-dark">
                {status === "pending"
                  ? "No order prescriptions are waiting."
                  : "No order prescriptions match this filter."}
              </Text>
              <Text className="mt-1.5 text-[13px] text-muted">
                Orders with prescription medicines appear here after checkout.
              </Text>
            </Box>
          ) : (
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-[13.5px]">
                <thead>
                  <tr>
                    {[
                      "Customer",
                      "Prescription",
                      "Delivery",
                      "Payment",
                      "Items",
                      "Payable",
                      "Status",
                      "Placed",
                    ].map((heading) => (
                      <th
                        key={heading}
                        className={cn(
                          "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                          ["Items", "Payable"].includes(heading) ? "text-right" : "text-left",
                        )}
                      >
                        {heading}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {orders.map((row) => {
                    const name = customerName(row);
                    return (
                      <tr key={row.id} className="hover:bg-wash-2/70">
                        <td className="border-t border-line px-3.5 py-[11px]">
                          <Button variant="link" asChild>
                            <Link to={`/order-prescriptions/${row.id}`}>{customerLabel(row)}</Link>
                          </Button>
                          {name ? (
                            <Text as="span" className="mt-0.5 block text-[11.5px] text-muted">
                              {name}
                            </Text>
                          ) : null}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px]">
                          {row.prescriptionFileName ? (
                            <Text
                              as="span"
                              className="inline-flex max-w-[220px] items-center truncate rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
                              title={row.prescriptionFileName}
                            >
                              {row.prescriptionFileName}
                            </Text>
                          ) : (
                            <Text as="span" className="text-muted">
                              No file
                            </Text>
                          )}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                          {deliveryLabel(row.deliveryType)}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                          {paymentLabel(row.paymentMethod)}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                          {row.lines.length}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums text-ink">
                          {money(row.payable)}
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px]">
                          <StatusPill status={row.status} />
                        </td>
                        <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap text-muted">
                          <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </Box>
          )}
        </Box>
      )}

      {orders.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-[12.5px] text-muted">
            {orders.length} order{orders.length === 1 ? "" : "s"} in this view
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
