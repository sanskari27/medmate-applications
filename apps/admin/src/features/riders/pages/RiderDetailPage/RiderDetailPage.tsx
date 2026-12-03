import { useEffect, useState, type ReactNode } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Field } from "@/components/ui/Field";
import { Heading } from "@/components/ui/Heading";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { cn } from "@/utils/className";
import { DocumentPreview } from "@/features/reviews/components/DocumentPreview";
import {
  canDecide,
  fieldValue,
  payoutLabel,
  formatWhen,
  partnerLabel,
  slotLabel,
  statusLabel,
  statusTone,
} from "../../model";
import { problemMessage } from "../../problemMessage";
import {
  useReadRiderFileQuery,
  useReviewRiderMutation,
  useRiderDetailQuery,
} from "../../riders.api";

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

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <Box className="border-b border-line px-[18px] py-[15px]">
        <Heading level={3} className="text-[15px]">
          {title}
        </Heading>
      </Box>
      <Box className="p-[18px]">{children}</Box>
    </Box>
  );
}

function usePreview(url: string | null) {
  const query = useReadRiderFileQuery(url ?? "", { skip: !url });
  const blob = query.currentData;
  const [src, setSrc] = useState<string | null>(null);

  useEffect(() => {
    if (!blob) {
      setSrc(null);
      return;
    }
    const next = URL.createObjectURL(blob);
    setSrc(next);
    return () => URL.revokeObjectURL(next);
  }, [blob]);

  return {
    src,
    error: query.isError ? problemMessage(query.error, "Could not open this file") : null,
    loading: query.isLoading || query.isFetching,
    contentType: blob?.type || "image/jpeg",
  };
}

export function RiderDetailPage() {
  const { accountId = "" } = useParams();
  const navigate = useNavigate();
  const detail = useRiderDetailQuery(accountId, { skip: accountId.length === 0 });
  const [review, pending] = useReviewRiderMutation();
  const [failure, setFailure] = useState<string | null>(null);
  const [slot, setSlot] = useState<string | null>(null);
  const [rejectOpen, setRejectOpen] = useState(false);
  const [comment, setComment] = useState("");
  const [confirming, setConfirming] = useState<"approve" | "reject" | null>(null);
  const rider = detail.data;
  const documentEntries = rider ? Object.entries(rider.documents) : [];
  const selectedSlot = slot ?? documentEntries[0]?.[0] ?? null;
  const selectedUrl = selectedSlot && rider ? (rider.documents[selectedSlot] ?? null) : null;
  const preview = usePreview(selectedUrl);

  async function approve() {
    if (!rider) return;
    setFailure(null);
    try {
      await review({ accountId: rider.accountId, body: { decision: "approve" } }).unwrap();
      navigate("/riders");
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this decision"));
      setConfirming(null);
    }
  }

  async function reject() {
    if (!rider) return;
    const trimmed = comment.trim();
    if (!trimmed) {
      setFailure("A comment is required.");
      setConfirming(null);
      return;
    }
    setFailure(null);
    try {
      await review({
        accountId: rider.accountId,
        body: { decision: "reject", comment: trimmed },
      }).unwrap();
      navigate("/riders");
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this decision"));
      setConfirming(null);
    }
  }

  if (detail.isError || !rider) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        {detail.isLoading ? (
          <Text className="text-[13.5px] text-muted">Loading rider</Text>
        ) : (
          <Text className="text-[12.5px] font-bold text-rose">
            {problemMessage(detail.error, "Could not open this rider")}
          </Text>
        )}
      </Box>
    );
  }

  const deciding = canDecide(rider.verificationStatus);
  const fields: [string, string][] = [
    ["Phone", fieldValue(rider.phone)],
    ["Partner type", partnerLabel(rider.partnerType)],
    ["WhatsApp", fieldValue(rider.whatsappNumber)],
    ["Email", fieldValue(rider.email)],
    ["Date of birth", fieldValue(rider.dateOfBirth)],
    ["Emergency contact", fieldValue(rider.emergencyPhone)],
    ["Referral code", fieldValue(rider.referralCode)],
    ["Aadhaar", fieldValue(rider.aadhaarNumber)],
    ["PAN", fieldValue(rider.panNumber)],
    ["Police consent", rider.policeConsent ? "Yes" : "No"],
    ["Payout", payoutLabel(rider.payoutKind)],
    ["Account holder", fieldValue(rider.accountHolder)],
    ["Account number", fieldValue(rider.accountNumber)],
    ["IFSC", fieldValue(rider.ifsc)],
    ["UPI", fieldValue(rider.upiId)],
    ["Payout confirmed", rider.payoutAccepted ? "Yes" : "No"],
    ["Driving licence", fieldValue(rider.drivingLicenceNumber)],
    ["Registration certificate", fieldValue(rider.registrationCertificateNumber)],
    ["Online", rider.online ? "Yes" : "No"],
    ["Reviewed", formatWhen(rider.reviewedAt)],
    ["Review comment", fieldValue(rider.reviewComment)],
  ];

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/riders">← Riders</Link>
        </Button>
      </Box>

      <Box className="mb-1.5 flex flex-wrap items-center gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">
          {rider.name?.trim() || "Rider"}
        </Text>
        <StatusPill status={rider.verificationStatus} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">
        {rider.submittedAt ? `Submitted ${formatWhen(rider.submittedAt)}` : "Not submitted yet"}
      </Text>

      <Stack className="gap-4">
        <Section title="Profile">
          <dl className="grid gap-3 sm:grid-cols-2">
            {fields.map(([label, value]) => (
              <div key={label} className={label === "Review comment" ? "sm:col-span-2" : "min-w-0"}>
                <dt>
                  <Text as="span" variant="label">
                    {label}
                  </Text>
                </dt>
                <dd className="mt-0.5">
                  <Text className="text-[13.5px] break-words whitespace-pre-wrap">{value}</Text>
                </dd>
              </div>
            ))}
          </dl>
        </Section>

        <Section title="Geotagged photos">
          {rider.photos.length === 0 ? (
            <Text className="text-[13.5px] text-muted">No photos were stored.</Text>
          ) : (
            <Stack className="gap-3">
              {rider.photos.map((photo) => (
                <PhotoCard
                  key={photo.id}
                  photoId={photo.id}
                  url={photo.url}
                  latitude={photo.latitude}
                  longitude={photo.longitude}
                />
              ))}
            </Stack>
          )}
        </Section>

        <Section title="Documents">
          {documentEntries.length === 0 ? (
            <Text className="text-[13.5px] text-muted">No documents were stored.</Text>
          ) : (
            <Stack className="gap-3">
              <div className="flex flex-wrap gap-2">
                {documentEntries.map(([key]) => (
                  <Button
                    key={key}
                    variant={selectedSlot === key ? "primary" : "line"}
                    size="sm"
                    aria-pressed={selectedSlot === key}
                    onClick={() => setSlot(key)}
                  >
                    {slotLabel(key)}
                  </Button>
                ))}
              </div>
              {selectedSlot ? (
                <DocumentPreview
                  label={slotLabel(selectedSlot)}
                  contentType={preview.contentType}
                  src={preview.src}
                  error={preview.error}
                  loading={preview.loading}
                />
              ) : null}
            </Stack>
          )}
        </Section>

        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          <Box className="border-b border-line px-[18px] py-[15px]">
            <Heading level={3} className="text-[15px]">
              Review
            </Heading>
            <Text className="mt-1 text-[12.5px] text-muted">
              {deciding
                ? "Approve the rider to let them go online, or reject with a comment."
                : "This rider is not waiting for review."}
            </Text>
          </Box>
          {deciding ? (
            <Box className="p-[18px]">
              <Stack className="gap-3">
                {failure && !confirming ? (
                  <Text className="text-[13px] font-bold text-rose">{failure}</Text>
                ) : null}
                {rejectOpen ? (
                  <Field label="Rejection comment" htmlFor="rider-rejection-comment">
                    <textarea
                      id="rider-rejection-comment"
                      value={comment}
                      onChange={(event) => {
                        setComment(event.target.value);
                        setFailure(null);
                      }}
                      rows={4}
                      className="w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none focus:border-mid focus:shadow-focus"
                    />
                  </Field>
                ) : null}
                <Stack direction="row" className="gap-2">
                  <Button
                    variant="primary"
                    disabled={pending.isLoading}
                    onClick={() => setConfirming("approve")}
                  >
                    Approve
                  </Button>
                  {rejectOpen ? (
                    <Button
                      variant="rose"
                      disabled={pending.isLoading}
                      onClick={() => setConfirming("reject")}
                    >
                      Reject rider
                    </Button>
                  ) : (
                    <Button
                      variant="rose"
                      disabled={pending.isLoading}
                      onClick={() => setRejectOpen(true)}
                    >
                      Reject
                    </Button>
                  )}
                </Stack>
              </Stack>
            </Box>
          ) : null}
        </Box>
      </Stack>

      {confirming ? (
        <ConfirmDialog
          title={confirming === "approve" ? "Approve this rider?" : "Reject this rider?"}
          body={
            confirming === "approve"
              ? "The rider will be able to mark themselves online."
              : "The rider stays blocked from going online. Documents stay locked."
          }
          tone={confirming === "approve" ? "positive" : "danger"}
          busy={pending.isLoading}
          error={failure}
          onClose={() => {
            if (!pending.isLoading) setConfirming(null);
          }}
        >
          <Button
            type="button"
            variant="ghost"
            disabled={pending.isLoading}
            onClick={() => setConfirming(null)}
          >
            Cancel
          </Button>
          <Button
            type="button"
            variant={confirming === "approve" ? "primary" : "rose"}
            disabled={pending.isLoading}
            onClick={() => {
              if (confirming === "approve") void approve();
              else void reject();
            }}
          >
            {confirming === "approve" ? "Approve" : "Reject rider"}
          </Button>
        </ConfirmDialog>
      ) : null}
    </Box>
  );
}

function PhotoCard({
  photoId,
  url,
  latitude,
  longitude,
}: {
  photoId: string;
  url: string;
  latitude: number;
  longitude: number;
}) {
  const preview = usePreview(url);
  return (
    <Stack className="gap-2">
      <Text className="text-[13px] text-muted">
        Photo {photoId.slice(0, 8)} · {latitude.toFixed(5)}, {longitude.toFixed(5)}
      </Text>
      <DocumentPreview
        label="Rider photo"
        contentType={preview.contentType}
        src={preview.src}
        error={preview.error}
        loading={preview.loading}
      />
    </Stack>
  );
}
