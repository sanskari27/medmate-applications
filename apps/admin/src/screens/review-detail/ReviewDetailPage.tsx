import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { DocumentsSection } from "@/components/molecules/DocumentsSection";
import { Notice } from "@/components/molecules/Notice";
import { FieldSections } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import type { ApplicationDetail, DecisionBody } from "@/libs/types/reviews";
import {
  applicationSections,
  decisionNote,
  decisionRoute,
  formatWhen,
  statusLabel,
  statusTone,
} from "@/libs/utils/reviews/reviewModel";
import { pharmaciesService } from "@/services/pharmacies";
import { reviewsService } from "@/services/reviews";
import { useAppDispatch, useAppSelector } from "@/store";
import { useAuthState, useCan } from "@/store/slices/auth";
import { fetchOwner, selectPharmacyDetail } from "@/store/slices/pharmacies";
import {
  decideApplication,
  fetchApplication,
  readReviewDocument,
  selectApplication,
} from "@/store/slices/reviews";
import { EmailPreview } from "./components/EmailPreview";

function rejectBody(live: boolean | null) {
  const back =
    "It comes back only after the owner fixes the details and both reviews approve them.";
  if (live) return `This takes the live shop offline. ${back}`;
  if (live === null) return `If this shop is live, this takes it offline. ${back}`;
  return "The owner can update the application and submit it again.";
}

const BACK = { to: "/reviews", label: "Applications" };

export function ReviewDetailPage() {
  const { pharmacyId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectApplication);
  const reload = useLoad(() => {
    if (!pharmacyId) return;
    void dispatch(fetchApplication(pharmacyId));
    void dispatch(fetchOwner(pharmacyId));
  }, pharmacyId);
  return (
    <LoadedRecord
      title="Application"
      back={BACK}
      state={detail}
      arg={pharmacyId}
      loading="Loading application"
      failed="Could not open this application"
      onRetry={reload}
    >
      {(data) => <ReviewRecord application={data} />}
    </LoadedRecord>
  );
}

function ReviewRecord({ application }: { application: ApplicationDetail }) {
  const dispatch = useAppDispatch();
  const account = useAuthState().session?.account ?? null;
  const can = useCan();
  const owner = useAppSelector(selectPharmacyDetail).data;
  // During a recheck the shop itself stays approved, and only the application is pending.
  const live = owner?.pharmacyId === application.pharmacyId ? owner.status === "approved" : null;
  const action = useAction("Could not save this decision");
  const { busy, error, run } = action;
  const {
    asked: open,
    ask,
    close,
    problem,
  } = useAsked<DecisionBody["decision"]>(action, () => [
    application.status,
    application.submittedAt,
  ]);
  const next = useQueueNext("/reviews", async () => {
    // Only the stages that this person can decide.
    const page = await reviewsService.listApplications({
      page: 1,
      size: 2,
      status: can("applications-final:act") ? undefined : "pending_compliance",
    });
    return page.applications.map((row) => row.pharmacyId);
  });
  const name = application.name?.trim() || "Application";
  const route = account ? decisionRoute(account, application.status) : null;
  const note = account
    ? decisionNote(account, application.status)
    : "This application is not waiting for review.";
  const final = route === "admin-decision";

  async function decide(body: DecisionBody) {
    const done = await run(async () => {
      await dispatch(
        decideApplication({ id: application.pharmacyId, route: route!, body }),
      ).unwrap();
      const result =
        body.decision === "reject"
          ? "is rejected"
          : final
            ? "is approved"
            : "moved to the final review";
      await next(application.pharmacyId, `${name} ${result}.`);
    });
    if (done) close();
  }

  return (
    <RecordPage
      title={name}
      back={BACK}
      error={problem}
      status={
        <StatusPill tone={statusTone(application.status)} label={statusLabel(application.status)} />
      }
      sub={[
        application.phone,
        application.submittedAt && `Submitted ${formatWhen(application.submittedAt)}`,
      ]
        .filter(Boolean)
        .join(" · ")}
      warnings={
        <>
          {live && application.status.startsWith("pending") ? (
            <Notice tone="warn">
              <strong>This shop is live</strong>
              <p className="m-0">
                The owner changed a tax number, a licence, the pharmacist, a document or the invoice
                signature, so the shop needs a new check. Check all of these below, because the
                exact change is not recorded. The shop keeps selling while you check. A rejection
                takes it offline.
              </p>
            </Notice>
          ) : null}
          {note ? <Notice tone="info">{note}</Notice> : null}
        </>
      }
      actions={
        route ? (
          <Button type="button" onClick={() => ask("approve")}>
            Approve
          </Button>
        ) : null
      }
      danger={
        route ? (
          <Button type="button" variant="rose" onClick={() => ask("reject")}>
            Reject
          </Button>
        ) : null
      }
      history={{ type: "pharmacy", id: application.pharmacyId }}
      tabs={[
        {
          id: "details",
          label: "Details",
          content: (
            <FieldSections
              sections={applicationSections(application)}
              reveal={(field, reason) =>
                pharmaciesService.number(application.pharmacyId, field, reason)
              }
            />
          ),
        },
        {
          id: "documents",
          label: "Documents",
          content: (
            <DocumentsSection
              documents={application.documents ?? []}
              load={(url) => dispatch(readReviewDocument(url)).unwrap()}
            />
          ),
        },
      ]}
    >
      {open === "approve" ? (
        <ActionDialog
          title="Approve this application?"
          confirm="Approve application"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={() => void decide({ decision: "approve" })}
          preview={() => (
            <EmailPreview id={application.pharmacyId} body={{ decision: "approve" }} />
          )}
        >
          <p className="m-0">
            {final ? `${name} becomes approved.` : `${name} moves to the final review by an admin.`}
          </p>
        </ActionDialog>
      ) : null}
      {open === "reject" ? (
        <ActionDialog
          title="Reject this application?"
          confirm="Reject application"
          tone="danger"
          reason={{
            label: "Rejection comment",
            hint: "The pharmacy reads this text. Do not write names of medicines or illnesses.",
            limit: 2000,
          }}
          preview={(comment) => (
            <EmailPreview id={application.pharmacyId} body={{ decision: "reject", comment }} />
          )}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(comment) => void decide({ decision: "reject", comment })}
        >
          <p className="m-0">{rejectBody(live)}</p>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
