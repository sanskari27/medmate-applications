import { useEffect, useState, type ReactNode } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  fetchOrder,
  readOrderPrescriptionFile,
  readParcelPhoto,
  selectOrder,
} from "@/store/slices/orders";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Heading, Text } from "@medmate/ui";
import { useAuthState } from "@/store/slices/auth";
import { canReviewPrescriptions } from "@/libs/utils/portalAccount/portalAccount";
import { cn } from "@/libs/utils/className";
import { StatusPill } from "@/components/molecules/StatusPill/StatusPill";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  prescriptionPages,
  shortId,
  statusLabel,
} from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { OrderActions } from "./components/OrderActions";
import type { OrderDetail } from "@/libs/types/orders";

function Section({
  title,
  action,
  children,
  flush = false,
  className,
}: {
  title: string;
  action?: ReactNode;
  children: ReactNode;
  flush?: boolean;
  className?: string;
}) {
  return (
    <Box
      className={cn("overflow-hidden rounded-xl border border-line bg-paper shadow-sm", className)}
    >
      <Box className="flex items-center justify-between gap-3 border-b border-line px-4 py-3.5">
        <Heading level={3} className="text-[15px]">
          {title}
        </Heading>
        {action}
      </Box>
      <Box className={flush ? "" : "p-4"}>{children}</Box>
    </Box>
  );
}

function Fact({ label, value }: { label: string; value: ReactNode }) {
  return (
    <div className="min-w-0">
      <Text as="span" variant="label">
        {label}
      </Text>
      <div className="mt-0.5 text-[13.5px] font-bold break-words text-ink">{value}</div>
    </div>
  );
}

function FilePreview({
  id,
  page,
  label,
  contentType,
}: {
  id: string;
  page: number;
  label: string;
  contentType: string | null;
}) {
  const dispatch = useAppDispatch();
  const [blob, setBlob] = useState<Blob | null>(null);
  const [blobError, setBlobError] = useState<string | null>(null);
  const [blobLoading, setBlobLoading] = useState(false);
  useEffect(() => {
    let cancelled = false;
    setBlob(null);
    setBlobLoading(true);
    setBlobError(null);
    void dispatch(readOrderPrescriptionFile({ id, page }))
      .unwrap()
      .then((next: Blob) => {
        if (!cancelled) setBlob(next);
      })
      .catch((error: unknown) => {
        if (!cancelled)
          setBlobError(typeof error === "string" ? error : "Could not open this file");
      })
      .finally(() => {
        if (!cancelled) setBlobLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, id, page]);
  const query = {
    data: blob,
    currentData: blob,
    error: blobError,
    isError: blobError != null,
    isLoading: blobLoading,
    isFetching: blobLoading,
  };
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    if (!query.data) {
      setSrc(null);
      return;
    }
    const next = URL.createObjectURL(query.data);
    setSrc(next);
    return () => URL.revokeObjectURL(next);
  }, [query.data]);

  const kind = contentType ?? query.data?.type ?? "";

  return (
    <Box className="grid min-h-[280px] place-items-center overflow-hidden rounded-md border border-line bg-wash-2">
      {query.isError ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">
          {problemMessage(query.error, "Could not open this file")}
        </Text>
      ) : query.isLoading || !src ? (
        <Text className="text-[13px] text-muted">Opening file</Text>
      ) : kind.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[520px] w-full object-contain" />
      ) : kind === "application/pdf" ? (
        <iframe title={label} src={src} className="h-[520px] w-full bg-paper" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This file cannot be previewed.
        </Text>
      )}
    </Box>
  );
}

function PrescriptionPages({
  id,
  fileName,
  contentType,
  count,
}: {
  id: string;
  fileName: string;
  contentType: string;
  count: number | undefined;
}) {
  const pages = prescriptionPages(count);
  return pages.map((page) => (
    <div key={page} className="grid gap-1.5">
      {pages.length > 1 ? (
        <Text variant="muted">
          Page {page + 1} of {pages.length}
        </Text>
      ) : null}
      <FilePreview
        id={id}
        page={page}
        label={pages.length > 1 ? `${fileName}, page ${page + 1}` : fileName}
        // The order names only the first page's type.
        contentType={page === 0 ? contentType : null}
      />
    </div>
  ));
}

function ParcelPreview({
  id,
  label,
  contentType,
}: {
  id: string;
  label: string;
  contentType: string;
}) {
  const dispatch = useAppDispatch();
  const [blob, setBlob] = useState<Blob | null>(null);
  const [blobError, setBlobError] = useState<string | null>(null);
  const [blobLoading, setBlobLoading] = useState(false);
  useEffect(() => {
    let cancelled = false;
    setBlob(null);
    setBlobLoading(true);
    setBlobError(null);
    void dispatch(readParcelPhoto(id))
      .unwrap()
      .then((next: Blob) => {
        if (!cancelled) setBlob(next);
      })
      .catch((error: unknown) => {
        if (!cancelled)
          setBlobError(
            typeof error === "string" ? error : "Could not open the sealed parcel photo",
          );
      })
      .finally(() => {
        if (!cancelled) setBlobLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, id]);
  const query = {
    data: blob,
    currentData: blob,
    error: blobError,
    isError: blobError != null,
    isLoading: blobLoading,
    isFetching: blobLoading,
  };
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    if (!query.data) {
      setSrc(null);
      return;
    }
    const next = URL.createObjectURL(query.data);
    setSrc(next);
    return () => URL.revokeObjectURL(next);
  }, [query.data]);

  return (
    <Box className="grid min-h-[220px] place-items-center overflow-hidden rounded-md border border-line bg-wash-2">
      {query.isError ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">
          {problemMessage(query.error, "Could not open the sealed parcel photo")}
        </Text>
      ) : query.isLoading || !src ? (
        <Text className="text-[13px] text-muted">Opening photo</Text>
      ) : contentType.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[520px] w-full object-contain" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This photo cannot be previewed.
        </Text>
      )}
    </Box>
  );
}

function feeRows(order: OrderDetail) {
  return [
    ["Merchandise", order.merchandise],
    ["Delivery", order.deliveryFee ?? order.delivery],
    ["Discount", order.discount],
    ["Tax", order.taxTotal],
    ["Platform fee", order.platformFee],
    ["Handling fee", order.handlingFee],
    ["COD fee", order.codFee],
    ["Instant fee", order.instantFee],
  ] as const;
}

export function OrderDetailPage() {
  const { orderId = "" } = useParams();
  const { session } = useAuthState();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectOrder);
  useEffect(() => {
    if (orderId.length === 0) return;
    void dispatch(fetchOrder(orderId));
  }, [dispatch, orderId]);
  const canReviewRx = canReviewPrescriptions(session?.account);

  if (detail.status === "failed") {
    return (
      <Box>
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(detail.error, "Could not load this order")}
        </Text>
      </Box>
    );
  }

  if (awaitingData(detail) || !detail.data) {
    return (
      <Box>
        <Text className="text-[13.5px] text-muted">Loading order</Text>
      </Box>
    );
  }

  const { order, rider, bills } = detail.data;
  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "Unknown";
  const name = order.customer?.displayName ?? order.address?.receiverName ?? null;
  const pharmacyName = (id: string) =>
    order.pharmacies.find((pharmacy) => pharmacy.pharmacyId === id)?.name ?? id;

  return (
    <Box className="grid gap-4">
      <Box className="rounded-xl border border-line bg-paper p-4 shadow-sm sm:p-5">
        <Button variant="ghost" size="sm" asChild>
          <Link to="/orders">← Orders</Link>
        </Button>
        <Box className="mt-3 flex flex-wrap items-center gap-2.5">
          <Text className="font-display text-[22px] font-extrabold text-dark">{phone}</Text>
          <StatusPill status={order.status} />
        </Box>
        <Text className="mt-1 font-mono text-[12px] text-muted" title={order.id}>
          {shortId(order.id)}
        </Text>
        <Text className="mt-1 text-[13px] text-muted">
          {name ? `${name} · ` : ""}
          Placed {formatWhen(order.createdAt)} · Updated {formatWhen(order.updatedAt)}
        </Text>
        <dl className="mt-4 grid grid-cols-2 gap-3 border-t border-line pt-4 sm:grid-cols-4">
          <Fact label="Payable" value={money(order.payable)} />
          <Fact
            label="Payment"
            value={
              order.payment
                ? `${paymentLabel(order.paymentMethod)} · ${statusLabel(order.payment.status)}`
                : paymentLabel(order.paymentMethod)
            }
          />
          <Fact label="Delivery" value={deliveryLabel(order.deliveryType)} />
          <Fact
            label="Delivery OTP"
            value={<span className="font-mono tracking-[0.18em]">{order.deliveryOtp}</span>}
          />
          <Fact label="Coupon" value={order.couponCode ?? "—"} />
        </dl>
      </Box>

      {order.status === "PRESCRIPTION_PENDING" && canReviewRx ? (
        <Box className="rounded-xl border border-amber-bg bg-amber-bg/60 px-4 py-3.5">
          <Text className="text-[13.5px] text-ink">
            This order is waiting for prescription review.{" "}
            <Button variant="link" asChild>
              <Link to={`/order-prescriptions/${order.id}`}>Open prescription queue</Link>
            </Button>
          </Text>
        </Box>
      ) : null}

      {order.statusNote ? (
        <Box className="rounded-xl border border-rose-bg bg-rose-bg/70 px-4 py-3.5">
          <Text as="span" variant="label" className="text-rose">
            Status note
          </Text>
          <Text className="mt-1 text-[13.5px] text-ink">{order.statusNote}</Text>
        </Box>
      ) : null}

      <OrderActions order={order} />

      <div className="grid items-start gap-4 lg:grid-cols-3">
        <div className="contents">
          <Section
            title="Items"
            action={<Text variant="muted">{order.lines.length}</Text>}
            flush
            className="lg:col-span-3"
          >
            <Box className="overflow-x-auto">
              <table className="w-full table-fixed border-separate border-spacing-0 text-[13.5px]">
                <colgroup>
                  <col className="w-[46%]" />
                  <col className="w-[28%]" />
                  <col className="w-[10%]" />
                  <col className="w-[16%]" />
                </colgroup>
                <thead>
                  <tr>
                    {["Product", "Pharmacy", "Qty", "Total"].map((heading) => (
                      <th
                        key={heading}
                        className={
                          heading === "Qty" || heading === "Total"
                            ? "bg-wash-2 px-4 py-2.5 text-right text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                            : "bg-wash-2 px-4 py-2.5 text-left text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                        }
                      >
                        {heading}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {order.lines.map((line) => (
                    <tr key={`${line.productId}-${line.pharmacyId}`}>
                      <td className="border-t border-line px-4 py-3">
                        <div className="flex items-start gap-2.5">
                          {line.image ? (
                            <img
                              src={line.image}
                              alt=""
                              className="h-10 w-10 rounded-sm border border-line object-cover"
                            />
                          ) : null}
                          <div className="min-w-0">
                            <Text className="font-bold text-ink">{line.name}</Text>
                            <Text className="mt-0.5 font-mono text-[11px] text-muted">
                              {line.productId}
                            </Text>
                            <Text className="mt-0.5 text-[12px] text-muted">
                              {money(line.unitPrice)} each
                            </Text>
                            {line.requiresPrescription ? (
                              <Text
                                as="span"
                                className="mt-1 inline-flex items-center rounded-full bg-amber-bg px-[9px] py-[3px] text-[11px] font-bold text-gold-d"
                              >
                                Rx required
                              </Text>
                            ) : null}
                          </div>
                        </div>
                      </td>
                      <td className="border-t border-line px-4 py-3 text-ink-2">
                        {pharmacyName(line.pharmacyId)}
                      </td>
                      <td className="border-t border-line px-4 py-3 text-right tabular-nums text-ink-2">
                        {line.qty}
                      </td>
                      <td className="border-t border-line px-4 py-3 text-right font-bold whitespace-nowrap tabular-nums text-ink">
                        {money(line.lineTotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Box>
          </Section>

          <Section title="Timeline">
            {order.events.length === 0 ? (
              <Text className="text-[13.5px] text-muted">No status events yet.</Text>
            ) : (
              <ol>
                {order.events.map((event, index) => (
                  <li key={`${event.status}-${event.occurredAt}-${index}`} className="flex gap-3">
                    <div className="flex w-3 flex-col items-center">
                      <span className="mt-1.5 h-2.5 w-2.5 shrink-0 rounded-full bg-mid ring-4 ring-wash" />
                      {index < order.events.length - 1 ? (
                        <span className="mt-1 w-px flex-1 bg-line" />
                      ) : null}
                    </div>
                    <div className={index < order.events.length - 1 ? "pb-4" : ""}>
                      <StatusPill status={event.status} />
                      <Text className="mt-1 text-[12.5px] text-muted">
                        <time dateTime={event.occurredAt}>{formatWhen(event.occurredAt)}</time>
                      </Text>
                    </div>
                  </li>
                ))}
              </ol>
            )}
          </Section>

          <Section title="Prescription" className="lg:col-span-2">
            {order.prescriptionContentType && order.prescriptionFileName ? (
              <div className="grid gap-3">
                <Text
                  as="span"
                  className="inline-flex w-fit max-w-full items-center truncate rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
                  title={order.prescriptionFileName}
                >
                  {order.prescriptionFileName}
                </Text>
                <PrescriptionPages
                  id={order.id}
                  fileName={order.prescriptionFileName}
                  contentType={order.prescriptionContentType}
                  count={order.prescriptionPages}
                />
              </div>
            ) : (
              <Text className="text-[13.5px] text-muted">No prescription file on this order.</Text>
            )}
          </Section>

          <Section title="Bills" flush className="lg:col-span-3">
            {bills.length === 0 ? (
              <Text className="p-4 text-[13.5px] text-muted">No online bills linked yet.</Text>
            ) : (
              <Box className="overflow-x-auto">
                <table className="w-full table-fixed border-separate border-spacing-0 text-[13.5px]">
                  <colgroup>
                    <col className="w-[22%]" />
                    <col className="w-[38%]" />
                    <col className="w-[16%]" />
                    <col className="w-[24%]" />
                  </colgroup>
                  <thead>
                    <tr>
                      {["Number", "Pharmacy", "Payable", "Sold"].map((heading) => (
                        <th
                          key={heading}
                          className={
                            heading === "Payable"
                              ? "bg-wash-2 px-4 py-2.5 text-right text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                              : "bg-wash-2 px-4 py-2.5 text-left text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                          }
                        >
                          {heading}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {bills.map((bill) => (
                      <tr key={`${bill.pharmacyId}-${bill.number}`}>
                        <td className="border-t border-line px-4 py-3 font-mono text-[12px] text-ink">
                          {bill.number}
                        </td>
                        <td className="border-t border-line px-4 py-3 text-ink-2">
                          {pharmacyName(bill.pharmacyId)}
                        </td>
                        <td className="border-t border-line px-4 py-3 text-right font-bold tabular-nums text-ink">
                          {money(bill.payable)}
                        </td>
                        <td className="border-t border-line px-4 py-3 whitespace-nowrap text-muted">
                          <time dateTime={bill.soldAt}>{formatWhen(bill.soldAt)}</time>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </Box>
            )}
          </Section>
        </div>

        <div className="contents">
          <Section title="Customer">
            <dl className="grid gap-3">
              <Fact label="Phone" value={order.customer?.phone ?? "—"} />
              <Fact label="Name" value={order.customer?.displayName ?? "—"} />
              <Fact
                label="Account"
                value={
                  <span className="font-mono text-[12px] font-medium">
                    {order.customer?.accountId ?? "—"}
                  </span>
                }
              />
              {order.reward ? (
                <Fact label="Wallet balance" value={String(order.reward.walletBalance)} />
              ) : null}
            </dl>
          </Section>

          <Section title="Delivery">
            {order.address ? (
              <div className="grid gap-2">
                <Text className="text-[14px] font-bold text-ink">{order.address.receiverName}</Text>
                <Text className="text-[13px] text-muted">{order.address.receiverPhone}</Text>
                <Text className="text-[13.5px] text-ink-2">
                  {order.address.line1}
                  {order.address.line2 ? `, ${order.address.line2}` : ""}
                </Text>
                <Text className="text-[13px] text-muted">
                  {[order.address.landmark, order.address.city, order.address.pincode]
                    .filter(Boolean)
                    .join(" · ")}
                </Text>
                {order.address.label ? (
                  <Text
                    as="span"
                    className="inline-flex w-fit items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-[11px] font-bold text-muted"
                  >
                    {order.address.label}
                  </Text>
                ) : null}
                {order.deliveryInstructions ? (
                  <Text className="rounded-sm border border-line bg-wash-2 px-3 py-2.5 text-[13px] text-ink-2">
                    {order.deliveryInstructions}
                  </Text>
                ) : null}
                {order.eta ? (
                  <Text className="text-[13px] text-muted">
                    ETA{" "}
                    {order.eta.minutesLow != null && order.eta.minutesHigh != null
                      ? `${order.eta.minutesLow}–${order.eta.minutesHigh} min`
                      : "—"}
                    {order.eta.distanceKm != null ? ` · ${order.eta.distanceKm.toFixed(1)} km` : ""}
                  </Text>
                ) : null}
              </div>
            ) : (
              <Text className="text-[13.5px] text-muted">No delivery address on this order.</Text>
            )}
          </Section>

          <Section title="Rider">
            {rider ? (
              <dl className="grid gap-3">
                <Fact label="Name" value={rider.displayName ?? "—"} />
                <Fact label="Phone" value={rider.phone ?? "—"} />
                <Fact
                  label="Account"
                  value={
                    <span className="font-mono text-[12px] font-medium">{rider.accountId}</span>
                  }
                />
              </dl>
            ) : (
              <Text className="text-[13.5px] text-muted">No rider assigned yet.</Text>
            )}
          </Section>

          <Section title="Sealed parcel">
            {detail.data.parcelPhoto ? (
              <div className="grid gap-3">
                <Text className="text-[13px] text-muted">{detail.data.parcelPhoto.fileName}</Text>
                <ParcelPreview
                  id={order.id}
                  label={detail.data.parcelPhoto.fileName}
                  contentType={detail.data.parcelPhoto.contentType}
                />
              </div>
            ) : (
              <Text className="text-[13.5px] text-muted">
                No sealed parcel photo on this order.
              </Text>
            )}
          </Section>

          <Section title="Pharmacies">
            {order.pharmacies.length === 0 ? (
              <Text className="text-[13.5px] text-muted">No pharmacy split on this order.</Text>
            ) : (
              <div className="grid gap-3">
                {order.pharmacies.map((pharmacy) => (
                  <div
                    key={pharmacy.pharmacyId}
                    className="rounded-md border border-line bg-wash-2/70 px-3 py-3"
                  >
                    <Text className="text-[14px] font-bold text-ink">
                      {pharmacy.name ?? "Pharmacy"}
                    </Text>
                    <Text className="mt-1 text-[12.5px] text-ink-2">
                      {pharmacy.pharmacistName ?? "Pharmacist unknown"}
                    </Text>
                    <Text className="mt-0.5 text-[12px] text-muted">
                      {pharmacy.drugLicenceNo ?? "No licence on file"}
                      {pharmacy.distanceKm != null ? ` · ${pharmacy.distanceKm.toFixed(1)} km` : ""}
                    </Text>
                    <Text className="mt-2 text-[13px] font-bold text-ink">
                      {money(pharmacy.payable)}
                    </Text>
                    <Text className="mt-0.5 text-[12px] text-muted">
                      Goods {money(pharmacy.merchandise)} · Delivery {money(pharmacy.delivery)} ·
                      Discount {money(pharmacy.discount)}
                    </Text>
                  </div>
                ))}
              </div>
            )}
          </Section>

          <Section title="Money">
            <dl className="grid gap-2">
              {feeRows(order).map(([label, value]) => (
                <div key={label} className="flex items-baseline justify-between gap-3">
                  <dt>
                    <Text as="span" className="text-[13px] text-muted">
                      {label}
                    </Text>
                  </dt>
                  <dd className="text-[13px] font-bold tabular-nums text-ink">{money(value)}</dd>
                </div>
              ))}
            </dl>
            <div className="mt-3 flex items-baseline justify-between gap-3 border-t border-line pt-3">
              <Text className="text-[13px] font-bold text-ink">Payable</Text>
              <Text className="font-display text-[18px] font-extrabold tabular-nums text-dark">
                {money(order.payable)}
              </Text>
            </div>
            <Text className="mt-2 text-[12px] text-muted">
              {order.currency}
              {order.couponCode ? ` · ${order.couponCode}` : ""}
            </Text>
          </Section>

          <Section title="Payment">
            {order.payment ? (
              <dl className="grid gap-3">
                <Fact label="Provider" value={order.payment.provider} />
                <Fact label="Status" value={statusLabel(order.payment.status)} />
                <Fact label="Environment" value={order.payment.environment} />
                <Fact label="Cashfree order" value={order.payment.orderId} />
              </dl>
            ) : (
              <Text className="text-[13.5px] text-muted">
                No online payment session on this order ({paymentLabel(order.paymentMethod)}).
              </Text>
            )}
          </Section>
        </div>
      </div>
    </Box>
  );
}
