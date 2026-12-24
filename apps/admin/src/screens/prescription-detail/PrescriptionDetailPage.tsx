import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { Notice } from "@/components/molecules/Notice";
import { PlainTable } from "@/components/molecules/PlainTable";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import type { DecisionBody, PrescriptionDetail } from "@/libs/types/prescriptions";
import { formatWhen, statusLabel, statusTone } from "@/libs/utils/prescriptions/model";
import { prescriptionsService } from "@/services/prescriptions";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  decidePrescription,
  fetchPrescription,
  readPrescriptionFile,
  selectPrescription,
} from "@/store/slices/prescriptions";
import { ApprovalForm } from "./components/ApprovalForm";

const BACK = { to: "/prescriptions", label: "Prescription uploads" };

export function PrescriptionDetailPage() {
  const { prescriptionId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectPrescription);
  const reload = useLoad(() => dispatch(fetchPrescription(prescriptionId)), prescriptionId);
  return (
    <LoadedRecord
      title="Prescription upload"
      back={BACK}
      state={detail}
      arg={prescriptionId}
      loading="Loading prescription"
      failed="Could not load this prescription"
      onRetry={reload}
    >
      {(upload) => <PrescriptionRecord upload={upload} />}
    </LoadedRecord>
  );
}

function PrescriptionRecord({ upload }: { upload: PrescriptionDetail }) {
  const dispatch = useAppDispatch();
  const action = useAction("Could not decide this prescription");
  const { busy, error, run } = action;
  const { asked, ask, close, problem } = useAsked<"reject">(action, () => upload.status);
  const next = useQueueNext("/prescriptions", async () => {
    const page = await prescriptionsService.list({ page: 1, size: 2, status: "pending" });
    return page.uploads.map((row) => row.id);
  });
  const pending = upload.status === "pending";
  const pages = upload.pages?.length
    ? upload.pages
    : [{ index: 0, fileName: upload.fileName, contentType: upload.contentType }];

  async function decide(body: DecisionBody) {
    const done = await run(async () => {
      await dispatch(decidePrescription({ id: upload.id, body })).unwrap();
      const result = body.decision === "approve" ? "approved" : "rejected";
      await next(upload.id, `The prescription of ${upload.customerPhone} is ${result}.`);
    });
    if (done) close();
  }

  return (
    <RecordPage
      title={`Prescription of ${upload.customerPhone}`}
      back={BACK}
      status={<StatusPill tone={statusTone(upload.status)} label={statusLabel(upload.status)} />}
      sub={`Uploaded ${formatWhen(upload.createdAt)}`}
      error={problem}
      warnings={
        upload.rejectionReason ? (
          <Notice tone="warn">Rejected: {upload.rejectionReason}</Notice>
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
          <Section title="Approve">
            <ApprovalForm busy={busy} onApprove={(body) => void decide(body)} />
          </Section>
        ) : undefined
      }
      history={{ type: "prescription", id: upload.id }}
      tabs={[
        {
          id: "details",
          label: "Details",
          content: (
            <>
              {upload.lines.length > 0 ? (
                <Section title="Approved medicines" flush>
                  <PlainTable
                    caption="Approved medicines"
                    columns={[
                      { key: "name", header: "Medicine", render: (line) => line.name },
                      {
                        key: "qty",
                        header: "Qty",
                        align: "right",
                        cellClassName: "tabular-nums",
                        render: (line) => line.qty,
                      },
                    ]}
                    rows={upload.lines}
                    rowKey={(line) => line.productId}
                  />
                </Section>
              ) : null}
              <Section title="Prescription">
                <div className="grid gap-4">
                  {pages.map((page) => (
                    <figure key={page.index} className="m-0 grid gap-1.5">
                      <figcaption className="text-[13px] break-all text-muted">
                        {page.fileName}
                      </figcaption>
                      <DocumentPreview
                        fileKey={`${upload.id}/${page.index}`}
                        label={page.fileName}
                        contentType={page.contentType}
                        load={() =>
                          dispatch(
                            readPrescriptionFile({ id: upload.id, page: page.index }),
                          ).unwrap()
                        }
                      />
                    </figure>
                  ))}
                </div>
              </Section>
            </>
          ),
        },
      ]}
    >
      {asked ? (
        <ActionDialog
          title="Reject this prescription?"
          confirm="Reject prescription"
          tone="danger"
          reason={{ label: "Rejection reason", hint: "The customer reads this.", limit: 240 }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void decide({ decision: "reject", reason })}
        >
          <Text className="text-sm">
            {upload.customerPhone} cannot order with this file and must upload it again.
          </Text>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
