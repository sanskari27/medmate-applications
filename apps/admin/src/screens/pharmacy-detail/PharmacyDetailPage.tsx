import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { DocumentsSection } from "@/components/molecules/DocumentsSection";
import { Notice } from "@/components/molecules/Notice";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FieldSections, Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import type { CodedReason } from "@/libs/types/approvals";
import type { OwnerDetail } from "@/libs/types/pharmacy";
import { codedReason } from "@/libs/utils/codeLabel";
import {
  formatWhen,
  missingSlots,
  ownerSections,
  rowName,
  slotLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/pharmacy/ownerModel";
import { pharmaciesService } from "@/services/pharmacies";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import {
  blockOwner,
  decideBlock,
  fetchOwner,
  readPharmacyDocument,
  requestBlock,
  selectPharmacyDetail,
  unblockOwner,
} from "@/store/slices/pharmacies";
import { BlockDialog, type BlockAction } from "./components/BlockDialog";
import { History } from "./components/History";
import { PharmacyActivity } from "./components/PharmacyActivity";

const DONE: Record<BlockAction, string> = {
  request: "The block request is sent to an admin.",
  approve: "The pharmacy is blocked.",
  reject: "The block request is rejected.",
  block: "The pharmacy is blocked.",
  unblock: "The pharmacy is unblocked.",
};

const BACK = { to: "/pharmacies", label: "Pharmacies" };

export function PharmacyDetailPage() {
  const { pharmacyId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectPharmacyDetail);
  const reload = useLoad(() => pharmacyId && dispatch(fetchOwner(pharmacyId)), pharmacyId);
  return (
    <LoadedRecord
      title="Pharmacy"
      back={BACK}
      state={detail}
      arg={pharmacyId}
      loading="Loading pharmacy"
      failed="Could not open this pharmacy"
      onRetry={reload}
    >
      {(data) => <PharmacyRecord detail={data} />}
    </LoadedRecord>
  );
}

function PharmacyRecord({ detail }: { detail: OwnerDetail }) {
  const can = useCan();
  const dispatch = useAppDispatch();
  const action = useAction("Could not update this block");
  const { busy, error, notice, run } = action;
  const id = detail.pharmacyId;
  const name = rowName(detail.name, detail.phone);
  const papers = can("pharmacy-tax:read");
  const admin = can("pharmacy-lock:act");
  const documents = detail.documents ?? [];
  const missing = missingSlots(documents);
  const { blockState, request } = detail;
  const {
    asked: open,
    ask,
    close,
    problem,
  } = useAsked<BlockAction>(action, () => [blockState, request?.id]);

  function send(what: BlockAction, reason: CodedReason) {
    if (what === "request") return dispatch(requestBlock({ id, reason })).unwrap();
    if (what === "block") return dispatch(blockOwner({ id, reason })).unwrap();
    if (what === "unblock") return dispatch(unblockOwner({ id, reason: reason.note })).unwrap();
    return dispatch(decideBlock({ id, requestId: request!.id, decision: what })).unwrap();
  }

  async function confirm(what: BlockAction, reason: CodedReason) {
    if (await run(() => send(what, reason), DONE[what])) close();
  }

  function button(what: BlockAction, label: string, variant: "line" | "rose" | "primary") {
    return (
      <Button type="button" variant={variant} onClick={() => ask(what)}>
        {label}
      </Button>
    );
  }

  const decides = admin && blockState === "requested" && request;
  return (
    <RecordPage
      title={name}
      back={BACK}
      status={<StatusPill tone={statusTone(detail.status)} label={statusLabel(detail.status)} />}
      sub={
        <>
          {[detail.phone, detail.city].filter(Boolean).join(" · ")}
          {can("payouts:read") ? (
            <>
              {" · "}
              <RecordLink to={`/payouts/shops/${id}`}>Open payouts</RecordLink>
            </>
          ) : null}
        </>
      }
      notice={notice}
      error={problem}
      warnings={
        <>
          {blockState === "blocked" ? (
            <Notice tone="warn">
              <strong>Blocked.</strong> The owner is restricted and pharmacy staff cannot sign in.
            </Notice>
          ) : null}
          {request ? (
            <Notice tone="warn">
              <strong>Block requested</strong> on{" "}
              <time dateTime={request.requestedAt}>{formatWhen(request.requestedAt)}</time>
              <Text className="text-[13.5px]">{codedReason(request)}</Text>
              {!admin && blockState === "requested" ? (
                <Text className="text-[13.5px]">Waiting for admin review.</Text>
              ) : null}
            </Notice>
          ) : null}
        </>
      }
      actions={
        decides
          ? button("reject", "Reject request", "line")
          : admin && blockState === "blocked"
            ? button("unblock", "Unblock pharmacy", "primary")
            : null
      }
      danger={
        <>
          {decides ? button("approve", "Approve block", "rose") : null}
          {admin && blockState === "clear" ? button("block", "Block pharmacy", "rose") : null}
          {can("pharmacy-lock:prepare") && blockState === "clear"
            ? button("request", "Ask to block", "rose")
            : null}
        </>
      }
      history={{ type: "pharmacy", id }}
      tabs={[
        {
          id: "overview",
          label: "Overview",
          content: (
            <>
              <FieldSections
                sections={ownerSections(detail, papers)}
                reveal={(field, reason) => pharmaciesService.number(id, field, reason)}
              />
              <History detail={detail} />
            </>
          ),
        },
        ...(papers
          ? [
              {
                id: "documents",
                label: "Documents",
                content: (
                  <>
                    <DocumentsSection
                      documents={documents}
                      load={(url) => dispatch(readPharmacyDocument(url)).unwrap()}
                    />
                    <Section title="Missing documents">
                      <Text className="text-[13.5px]">
                        {missing.length === 0
                          ? "Every document slot is stored."
                          : missing.map(slotLabel).join(", ")}
                      </Text>
                    </Section>
                  </>
                ),
              },
            ]
          : []),
        ...(can("pharmacy-trading:read")
          ? [{ id: "activity", label: "Activity", content: <PharmacyActivity pharmacyId={id} /> }]
          : []),
      ]}
    >
      {open ? (
        <BlockDialog
          action={open}
          name={name}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void confirm(open, reason)}
        />
      ) : null}
    </RecordPage>
  );
}
