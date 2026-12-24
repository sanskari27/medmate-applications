import { Link, useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { RightHolders } from "@/components/molecules/RightHolders";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import {
  canDecide,
  formatWhen,
  riderName,
  statusLabel,
  statusTone,
  type RiderDetail,
} from "@/libs/utils/riders/model";
import { ridersService, type ReviewBody } from "@/services/riders";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchRider, reviewRider, selectRider } from "@/store/slices/riders";
import { BankChange, useBankDecision } from "./components/BankChange";
import { RiderDocuments } from "./components/RiderDocuments";
import { RiderMoney } from "./components/RiderMoney";
import { RiderOverview } from "./components/RiderOverview";

const COMMENT_LIMIT = 2000;

const BACK = { to: "/riders", label: "Riders" };

export function RiderDetailPage() {
  const { accountId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectRider);
  const reload = useLoad(() => accountId && dispatch(fetchRider(accountId)), accountId);
  return (
    <LoadedRecord
      title="Rider"
      back={BACK}
      state={detail}
      arg={accountId}
      loading="Loading rider"
      failed="Could not open this rider"
      onRetry={reload}
    >
      {(rider) => <RiderRecord rider={rider} />}
    </LoadedRecord>
  );
}

function RiderRecord({ rider }: { rider: RiderDetail }) {
  const can = useCan();
  const reviewer = can("riders:act");
  const dispatch = useAppDispatch();
  const action = useAction("Could not save this decision");
  const { busy, error, run } = action;
  const { asked, ask, close, problem } = useAsked<ReviewBody["decision"]>(action, () => [
    rider.verificationStatus,
    rider.submittedAt,
  ]);
  const bank = useBankDecision(rider);
  const next = useQueueNext("/riders", async () => {
    const page = await ridersService.listRiders({ page: 1, size: 2, status: "pending" });
    return page.riders.map((row) => row.accountId);
  });
  // The keys: a full number that was shown belongs to the details of that moment.
  const money = (
    <>
      {rider.bankChange ? (
        <BankChange
          key={rider.bankChange.id}
          rider={rider}
          change={rider.bankChange}
          decision={bank}
        />
      ) : null}
      <RiderMoney key={`money ${rider.bankChange?.id}`} rider={rider} phone={!reviewer} />
    </>
  );
  const name = riderName(rider.name);
  const deciding = reviewer && canDecide(rider.verificationStatus);

  async function decide(body: ReviewBody) {
    const done = await run(async () => {
      await dispatch(reviewRider({ accountId: rider.accountId, body })).unwrap();
      const result = body.decision === "approve" ? "approved" : "rejected";
      await next(rider.accountId, `${name} is ${result}.`);
    });
    if (done) close();
  }

  return (
    <RecordPage
      title={name}
      back={BACK}
      notice={bank.notice}
      error={problem ?? bank.problem}
      status={
        <StatusPill
          tone={statusTone(rider.verificationStatus)}
          label={statusLabel(rider.verificationStatus)}
        />
      }
      sub={
        !reviewer
          ? "Bank details for payments"
          : rider.submittedAt
            ? `Submitted ${formatWhen(rider.submittedAt)}`
            : "Not submitted yet"
      }
      warnings={
        <>
          {reviewer && !deciding ? (
            <Notice tone="info">This rider is not waiting for review.</Notice>
          ) : null}
          {reviewer && rider.bankChange ? (
            <Notice tone="warn">
              The rider changed the bank details on {formatWhen(rider.bankChange.changedAt)}.{" "}
              {can("rider-bank:act") ? (
                "Call the rider before they are used."
              ) : (
                <>
                  Somebody must call the rider before they are used.{" "}
                  <RightHolders what="This call" right="rider-bank:act" />
                </>
              )}{" "}
              <Link to="?tab=money" className="text-inherit underline">
                Open the bank details
              </Link>
            </Notice>
          ) : null}
        </>
      }
      actions={
        deciding ? (
          <Button type="button" onClick={() => ask("approve")}>
            Approve
          </Button>
        ) : null
      }
      danger={
        deciding ? (
          <Button type="button" variant="rose" onClick={() => ask("reject")}>
            Reject
          </Button>
        ) : null
      }
      history={{ type: "rider", id: rider.accountId }}
      tabs={
        reviewer
          ? [
              { id: "overview", label: "Overview", content: <RiderOverview rider={rider} /> },
              { id: "documents", label: "Documents", content: <RiderDocuments rider={rider} /> },
              { id: "money", label: "Money", content: money },
            ]
          : undefined
      }
    >
      {reviewer ? null : money}
      {asked === "approve" ? (
        <ActionDialog
          title="Approve this rider?"
          confirm="Approve rider"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={() => void decide({ decision: "approve" })}
        >
          <Text className="text-sm">{name} will be able to mark themselves online.</Text>
        </ActionDialog>
      ) : null}
      {asked === "reject" ? (
        <ActionDialog
          title="Reject this rider?"
          confirm="Reject rider"
          tone="danger"
          reason={{ label: "Rejection comment", limit: COMMENT_LIMIT }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(comment) => void decide({ decision: "reject", comment })}
        >
          <Text className="text-sm">
            {name} cannot go online. They can replace their documents and submit again.
          </Text>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
