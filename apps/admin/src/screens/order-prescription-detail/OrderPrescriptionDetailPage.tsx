import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { DocumentPages } from "@/components/molecules/DocumentPreview";
import { Notice } from "@/components/molecules/Notice";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import type { DecisionBody, StaffOrder } from "@/libs/types/orderPrescriptions";
import {
  deliveryLabel,
  formatWhen,
  paymentLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/orderPrescriptions/model";
import { orderPrescriptionsService } from "@/services/orderPrescriptions";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  decideOrderPrescription,
  fetchOrderPrescription,
  readOrderPrescriptionFile,
  selectOrderPrescription,
} from "@/store/slices/orderPrescriptions";
import { DecisionDialog } from "./components/DecisionDialog";
import { RxItems } from "./components/RxItems";
import { RxPeople } from "./components/RxPeople";

const BACK = { to: "/order-prescriptions", label: "Order prescriptions" };

export function OrderPrescriptionDetailPage() {
  const { orderId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectOrderPrescription);
  const reload = useLoad(() => orderId && dispatch(fetchOrderPrescription(orderId)), orderId);
  return (
    <LoadedRecord
      title="Order prescription"
      back={BACK}
      state={detail}
      arg={orderId}
      loading="Loading order prescription"
      failed="Could not load this order prescription"
      onRetry={reload}
    >
      {(order) => <OrderPrescriptionRecord order={order} />}
    </LoadedRecord>
  );
}

function OrderPrescriptionRecord({ order }: { order: StaffOrder }) {
  const dispatch = useAppDispatch();
  const action = useAction("Could not decide this prescription");
  const { busy, error, run } = action;
  const { asked, ask, close, problem } = useAsked<DecisionBody["decision"]>(action, () => [
    order.status,
    order.prescriptionFileName,
    order.prescriptionPages,
  ]);
  const next = useQueueNext("/order-prescriptions", async () => {
    const page = await orderPrescriptionsService.list({ page: 1, size: 2, status: "pending" });
    return page.orders.map((row) => row.id);
  });
  const pending = order.status === "PRESCRIPTION_PENDING";
  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "an unknown customer";
  const rxLines = order.lines.filter((line) => line.requiresPrescription).length;

  async function decide(body: DecisionBody) {
    const done = await run(async () => {
      await dispatch(decideOrderPrescription({ id: order.id, body })).unwrap();
      const result = body.decision === "approve" ? "verified" : "rejected";
      await next(order.id, `The prescription of ${phone} is ${result}.`);
    });
    if (done) close();
  }

  return (
    <RecordPage
      title={`Prescription of ${phone}`}
      back={BACK}
      error={problem}
      status={<StatusPill tone={statusTone(order.status)} label={statusLabel(order.status)} />}
      sub={[
        deliveryLabel(order.deliveryType),
        paymentLabel(order.paymentMethod),
        `Placed ${formatWhen(order.createdAt)}`,
        rxLines > 0 ? `${rxLines} Rx item${rxLines === 1 ? "" : "s"}` : "",
      ]
        .filter(Boolean)
        .join(" · ")}
      warnings={
        order.statusNote ? <Notice tone="warn">Status note: {order.statusNote}</Notice> : null
      }
      actions={
        pending ? (
          <Button type="button" onClick={() => ask("approve")}>
            Verify prescription
          </Button>
        ) : null
      }
      danger={
        pending ? (
          <Button type="button" variant="rose" onClick={() => ask("reject")}>
            Reject
          </Button>
        ) : null
      }
      aside={<RxPeople order={order} />}
      history={{ type: "order", id: order.id }}
      tabs={[
        {
          id: "details",
          label: "Details",
          content: (
            <>
              <Section title="Prescription">
                {order.prescriptionContentType && order.prescriptionFileName ? (
                  <div className="grid gap-3">
                    <Text className="text-[13px] break-all text-muted">
                      {order.prescriptionFileName}
                    </Text>
                    <DocumentPages
                      fileKey={order.id}
                      name={order.prescriptionFileName}
                      contentType={order.prescriptionContentType}
                      count={order.prescriptionPages}
                      load={(page) =>
                        dispatch(readOrderPrescriptionFile({ id: order.id, page })).unwrap()
                      }
                    />
                  </div>
                ) : (
                  <Text className="text-[13.5px] text-muted">
                    No prescription file on this order.
                  </Text>
                )}
              </Section>
              <RxItems order={order} />
            </>
          ),
        },
      ]}
    >
      {asked ? (
        <DecisionDialog
          decision={asked}
          order={order}
          busy={busy}
          error={error}
          onDecide={(body) => void decide(body)}
          onClose={close}
        />
      ) : null}
    </RecordPage>
  );
}
