import { useState } from "react";
import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useBlobPreview } from "@/libs/hooks/useBlobPreview";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import { formatWhen } from "@/libs/utils/orders/model";
import {
  caseParty,
  caseRows,
  statusLabel,
  statusTone,
  type SupportCase,
  type SupportMessage,
} from "@/libs/utils/support/model";
import { supportService } from "@/services/support";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import {
  claimCase,
  fetchCase,
  resolveCase,
  selectCase,
  sendCaseMessage,
  useSupportStream,
} from "@/store/slices/support";

const BACK = { to: "/support", label: "Cases" };

function MessageImage({ messageId }: { messageId: string }) {
  const photo = useBlobPreview(
    messageId,
    () => supportService.messageImage(messageId),
    "Could not open the photo",
  );
  if (!photo.src) {
    return <Text className="text-[12.5px] text-muted">{photo.error ?? "Opening the photo"}</Text>;
  }
  return <img src={photo.src} alt="Photo" className="my-2 max-h-72 max-w-full rounded-sm" />;
}

function Messages({ messages }: { messages: SupportMessage[] }) {
  if (messages.length === 0) return <Text className="text-[13.5px] text-muted">No messages.</Text>;
  return (
    <ol className="m-0 grid list-none gap-4 p-0">
      {messages.map((message) => (
        <li key={message.id}>
          <Text className="text-[13px]">
            <span className="font-semibold text-ink">{message.authorName || "Support"}</span>{" "}
            <time dateTime={message.createdAt} className="text-muted">
              {formatWhen(message.createdAt)}
            </time>
          </Text>
          {message.hasImage ? <MessageImage messageId={message.id} /> : null}
          <Text className="mt-0.5 max-w-[80ch] text-sm break-words whitespace-pre-wrap text-ink">
            {message.body}
          </Text>
        </li>
      ))}
    </ol>
  );
}

export function SupportCasePage() {
  const { caseId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectCase);
  const reload = useLoad(() => dispatch(fetchCase(caseId)), caseId);
  useSupportStream(reload);
  return (
    <LoadedRecord
      title="Case"
      back={BACK}
      state={detail}
      arg={caseId}
      loading="Loading the case"
      failed="Could not load this case"
      onRetry={reload}
    >
      {(item) => <CaseRecord item={item} />}
    </LoadedRecord>
  );
}

function CaseRecord({ item }: { item: SupportCase }) {
  const handler = useCan()("support:act");
  const dispatch = useAppDispatch();
  const next = useQueueNext(
    BACK.to,
    async () =>
      caseRows(await supportService.cases({ page: 1, size: 2, status: "waiting" })).map(
        (row) => row.id,
      ),
    "/support/cases",
  );
  const [text, setText] = useState("");
  const { busy, error, notice, run } = useAction("Could not update this case");
  const closed = item.status === "resolved";
  return (
    <RecordPage
      title={item.subject}
      back={BACK}
      status={<StatusPill tone={statusTone(item.status)} label={statusLabel(item.status)} />}
      sub={`${item.ticketNumber} · opened ${formatWhen(item.createdAt)}`}
      notice={notice}
      error={error}
      actions={
        handler && !closed ? (
          <>
            {item.status === "waiting" ? (
              <Button
                disabled={busy}
                onClick={() =>
                  void run(
                    () => dispatch(claimCase(item.id)).unwrap(),
                    "You work on this case now.",
                  )
                }
              >
                Pick up
              </Button>
            ) : null}
            <Button
              variant="line"
              disabled={busy}
              onClick={() =>
                void run(async () => {
                  await dispatch(resolveCase(item.id)).unwrap();
                  await next(item.id, `Case ${item.ticketNumber} is resolved.`);
                })
              }
            >
              Mark resolved
            </Button>
          </>
        ) : null
      }
      aside={
        <Section title="Case">
          <FactList
            items={[
              [
                "From",
                item.pharmacyId ? (
                  <RecordLink to={`/pharmacies/${item.pharmacyId}`} right="pharmacies:read">
                    {caseParty(item)}
                  </RecordLink>
                ) : (
                  caseParty(item)
                ),
              ],
              ["Category", item.category],
              ["Assigned to", item.assigneeName || "Unassigned"],
              ["Resolved", item.resolvedAt ? formatWhen(item.resolvedAt) : null],
            ]}
          />
        </Section>
      }
      history={{ type: "case", id: item.id }}
      tabs={[
        {
          id: "messages",
          label: "Messages",
          content: (
            <>
              <Section title="Messages">
                <Messages messages={item.messages ?? []} />
                {handler && !closed ? (
                  <form
                    className="mt-5 grid gap-2 border-t border-line pt-4"
                    onSubmit={(event) => {
                      event.preventDefault();
                      void run(async () => {
                        await dispatch(
                          sendCaseMessage({ id: item.id, text: text.trim() }),
                        ).unwrap();
                        setText("");
                      });
                    }}
                  >
                    <label htmlFor="case-message" className="text-xs font-bold text-ink-2">
                      Message
                    </label>
                    <textarea
                      id="case-message"
                      rows={3}
                      value={text}
                      onChange={(event) => setText(event.target.value)}
                      className="w-full resize-y rounded-sm border border-line-2 bg-paper px-3 py-2 text-sm text-ink outline-none focus:border-mid focus:shadow-focus"
                    />
                    <div className="flex justify-end">
                      <Button type="submit" disabled={busy || !text.trim()}>
                        Send
                      </Button>
                    </div>
                  </form>
                ) : null}
              </Section>
            </>
          ),
        },
      ]}
    />
  );
}
