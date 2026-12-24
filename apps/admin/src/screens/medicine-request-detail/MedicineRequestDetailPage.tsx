import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { FactList, Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import type { MedicineRequestDetail, RequestDecision } from "@/libs/types/medicineRequests";
import {
  formatWhen,
  prescriptionNeedLabel,
  statusLabel,
  statusTone,
  timingLabel,
} from "@/libs/utils/medicineRequests/model";
import { medicineRequestsService } from "@/services/medicineRequests";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  decideMedicineRequest,
  fetchMedicineRequest,
  selectMedicineRequest,
} from "@/store/slices/medicineRequests";
import { CompleteForm } from "./components/CompleteForm";

const BACK = { to: "/medicine-requests", label: "Medicine requests" };

export function MedicineRequestDetailPage() {
  const { requestId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectMedicineRequest);
  const reload = useLoad(() => requestId && dispatch(fetchMedicineRequest(requestId)), requestId);
  return (
    <LoadedRecord
      title="Medicine request"
      back={BACK}
      state={detail}
      arg={requestId}
      loading="Loading request"
      failed="Could not load this request"
      onRetry={reload}
    >
      {(request) => <RequestRecord request={request} />}
    </LoadedRecord>
  );
}

function RequestRecord({ request }: { request: MedicineRequestDetail }) {
  const dispatch = useAppDispatch();
  const action = useAction("Could not decide this request");
  const { busy, error, run } = action;
  const { asked, ask, close, problem } = useAsked<"reject">(action, () => request.status);
  const next = useQueueNext("/medicine-requests", async () => {
    const page = await medicineRequestsService.list({ page: 1, size: 2, status: "pending" });
    return page.requests.map((row) => row.id);
  });
  const pending = request.status === "pending";

  async function decide(body: RequestDecision) {
    const done = await run(async () => {
      await dispatch(decideMedicineRequest({ id: request.id, body })).unwrap();
      const result = body.decision === "complete" ? "completed" : "rejected";
      await next(request.id, `The request for ${request.name} is ${result}.`);
    });
    if (done) close();
  }

  return (
    <RecordPage
      title={`${request.name} × ${request.qty}`}
      back={BACK}
      status={<StatusPill tone={statusTone(request.status)} label={statusLabel(request.status)} />}
      sub={`Requested ${formatWhen(request.createdAt)}`}
      error={problem}
      warnings={
        request.rejectionReason ? (
          <Notice tone="warn">Rejection reason: {request.rejectionReason}</Notice>
        ) : null
      }
      danger={
        pending ? (
          <Button type="button" variant="rose" onClick={() => ask("reject")}>
            Reject
          </Button>
        ) : null
      }
      aside={
        pending ? (
          <Section title="Complete">
            <CompleteForm
              busy={busy}
              onComplete={(productId, expiresOn) =>
                void decide({ decision: "complete", productId, expiresOn })
              }
            />
          </Section>
        ) : undefined
      }
      history={{ type: "medicine_request", id: request.id }}
      tabs={[
        {
          id: "details",
          label: "Details",
          content: (
            <>
              <Section title="Request">
                <FactList
                  columns={2}
                  items={[
                    ["Customer", request.customerPhone],
                    ["Prescription", prescriptionNeedLabel(request.prescription)],
                    ["Timing", timingLabel(request.timing)],
                    ["Needed by", formatWhen(request.neededAt)],
                  ]}
                />
              </Section>
              {request.productName ? (
                <Section title="Attached medicine">
                  <Text className="text-[13.5px] font-medium">
                    {request.productName} · {request.qty}
                  </Text>
                </Section>
              ) : null}
            </>
          ),
        },
      ]}
    >
      {asked ? (
        <ActionDialog
          title="Reject this request?"
          confirm="Reject request"
          tone="danger"
          reason={{ label: "Rejection reason", hint: "The customer reads this.", limit: 240 }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void decide({ decision: "reject", reason })}
        >
          <p className="m-0">
            {request.customerPhone} is told that MedMate will not source {request.name}. This cannot
            be undone.
          </p>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
