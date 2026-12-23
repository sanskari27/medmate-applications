import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  decideApplication,
  fetchApplication,
  selectApplication,
  selectApplicationDecision,
} from "@/store/slices/reviews";
import { fetchOwner, selectPharmacyDetail } from "@/store/slices/pharmacies";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Button, Heading, Stack, Text } from "@medmate/ui";
import { useAuthState } from "@/store/slices/auth";
import { DecisionBar } from "./components/DecisionBar";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { FieldSections } from "./components/FieldSections";
import { useFilePreview } from "./useFilePreview";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  applicationSections,
  decisionNote,
  decisionRoute,
  slotLabel,
} from "@/libs/utils/reviews/reviewModel";
import type { ApplicationDocument } from "@/libs/types/reviews";

function DocumentPanel({
  documents,
  selected,
  onSelect,
}: {
  documents: ApplicationDocument[];
  selected: ApplicationDocument | null;
  onSelect: (slot: string) => void;
}) {
  const preview = useFilePreview(selected);
  const label = selected ? slotLabel(selected.slot) : "";
  return (
    <section className="rounded-lg border border-line bg-paper px-4 py-4">
      <Heading level={3} className="text-[15px]">
        Documents
      </Heading>
      {documents.length === 0 ? (
        <Text className="mt-3 text-[13.5px] text-muted">No documents were stored.</Text>
      ) : (
        <Stack className="mt-3 gap-3">
          <div className="flex flex-wrap gap-2">
            {documents.map((document) => {
              const active = selected?.slot === document.slot;
              return (
                <Button
                  key={document.slot}
                  variant={active ? "primary" : "line"}
                  size="sm"
                  aria-pressed={active}
                  onClick={() => onSelect(document.slot)}
                >
                  {slotLabel(document.slot)}
                </Button>
              );
            })}
          </div>
          <DocumentPreview
            label={label}
            contentType={selected!.contentType}
            src={preview.src}
            error={preview.error}
            loading={preview.loading}
          />
        </Stack>
      )}
    </section>
  );
}

export function ReviewDetailPage() {
  const { pharmacyId = "" } = useParams();
  const navigate = useNavigate();
  const account = useAuthState().session?.account ?? null;
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectApplication);
  useEffect(() => {
    if (pharmacyId.length === 0) return;
    void dispatch(fetchApplication(pharmacyId));
    void dispatch(fetchOwner(pharmacyId));
  }, [dispatch, pharmacyId]);
  const owner = useAppSelector(selectPharmacyDetail).data;
  // During a recheck the shop itself stays approved, and only the application is pending.
  const live = owner?.pharmacyId === pharmacyId ? owner.status === "approved" : null;
  const decision = useAppSelector(selectApplicationDecision);
  const decide = (arg: Parameters<typeof decideApplication>[0]) => dispatch(decideApplication(arg));
  const [failure, setFailure] = useState<string | null>(null);
  const [slot, setSlot] = useState<string | null>(null);
  const application = detail.data;
  const documents = application?.documents ?? [];
  const selected = documents.find((document) => document.slot === slot) ?? documents[0] ?? null;

  async function approve() {
    const route = decisionRoute(account!, application!.status)!;
    setFailure(null);
    try {
      await decide({ id: application!.pharmacyId, route, body: { decision: "approve" } }).unwrap();
      navigate("/reviews");
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this decision"));
    }
  }

  async function reject(comment: string) {
    const route = decisionRoute(account!, application!.status)!;
    setFailure(null);
    try {
      await decide({
        id: application!.pharmacyId,
        route,
        body: { decision: "reject", comment },
      }).unwrap();
      navigate("/reviews");
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this decision"));
    }
  }

  if (awaitingData(detail)) {
    return <Text className="text-[13.5px] text-muted">Loading application</Text>;
  }
  if (detail.status === "failed" || !application) {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(detail.error, "Could not open this application")}
      </Text>
    );
  }

  const note = account
    ? decisionNote(account, application.status)
    : "This application is not waiting for review.";

  return (
    <Stack className="gap-4">
      <Stack className="gap-2">
        <Button variant="link" asChild className="w-fit text-[13px]">
          <Link to="/reviews">All applications</Link>
        </Button>
        <Heading level={2} className="text-[24px]">
          {application.name?.trim() || "Application"}
        </Heading>
      </Stack>
      {live && application.status.startsWith("pending") ? (
        <section className="rounded-lg border border-amber-bg bg-amber-bg/60 px-4 py-3.5">
          <Heading level={3} className="text-[15px]">
            This shop is live
          </Heading>
          <Text className="mt-1 text-[13.5px] text-ink">
            The owner changed a tax number, a licence, the pharmacist, a document or the invoice
            signature, so the shop needs a new check. Check all of these below, because the exact
            change is not recorded. The shop keeps selling while you check. A rejection takes it
            offline.
          </Text>
        </section>
      ) : null}
      <div className="grid items-start gap-4 min-[1100px]:grid-cols-[minmax(0,1.15fr)_minmax(300px,0.85fr)]">
        <FieldSections sections={applicationSections(application)} />
        <Stack className="gap-4">
          <DocumentPanel documents={documents} selected={selected} onSelect={setSlot} />
          <DecisionBar
            note={note}
            live={live}
            busy={decision.status === "loading"}
            error={failure}
            onApprove={() => void approve()}
            onReject={(comment) => void reject(comment)}
          />
        </Stack>
      </div>
    </Stack>
  );
}
