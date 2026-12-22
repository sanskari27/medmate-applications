import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  claimCase,
  fetchCase,
  resolveCase as resolveCaseThunk,
  selectCase,
  selectCaseSend,
  sendCaseMessage,
  useSupportStream,
} from "@/store/slices/support";
import { Link, useParams } from "react-router-dom";
import { useAuthState } from "@/store/slices/auth";
import { canHandleSupportCases } from "@/libs/utils/portalAccount/portalAccount";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { caseParty, statusLabel } from "@/libs/utils/support/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { supportService } from "@/services/support";

function MessageImage({ messageId }: { messageId: string }) {
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    let cancelled = false;
    let objectUrl = "";
    void supportService
      .messageImage(messageId)
      .then((blob) => {
        if (cancelled) return;
        objectUrl = URL.createObjectURL(blob);
        setSrc(objectUrl);
      })
      .catch(() => {
        if (!cancelled) setSrc(null);
      });
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [messageId]);
  if (!src) return null;
  return <img src={src} alt="Photo" className="mt-2 max-h-40 rounded-sm" />;
}

export function SupportCasePage() {
  const { caseId = "" } = useParams();
  useSupportStream({ caseId });
  const account = useAuthState().session?.account;
  const handler = canHandleSupportCases(account);
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectCase);
  useEffect(() => {
    if (!caseId) return;
    void dispatch(fetchCase(caseId));
  }, [dispatch, caseId]);
  const claim = (arg: Parameters<typeof claimCase>[0]) => dispatch(claimCase(arg));
  const sendState = useAppSelector(selectCaseSend);
  const sendMessage = (arg: Parameters<typeof sendCaseMessage>[0]) =>
    dispatch(sendCaseMessage(arg));
  const resolveCase = (arg: Parameters<typeof resolveCaseThunk>[0]) =>
    dispatch(resolveCaseThunk(arg));
  const [text, setText] = useState("");
  const item = detail.data;
  const failure = detail.error ?? sendState.error;
  const resolved = item?.status === "resolved";

  async function send() {
    const body = text.trim();
    try {
      await sendMessage({ id: item!.id, text: body }).unwrap();
    } catch {
      return;
    }
    setText("");
  }

  if (awaitingData(detail))
    return <Text className="text-[13.5px] text-muted">Loading support</Text>;
  if (!item) {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(failure, "Could not load this case")}
      </Text>
    );
  }

  return (
    <Stack className="mx-auto w-full max-w-[760px] gap-4">
      <Link to="/support" className="text-[13px] font-bold text-mid">
        All cases
      </Link>
      <Box className="rounded-md border border-line bg-paper p-5">
        <Heading level={3}>{item.subject}</Heading>
        <Text className="mt-1 text-[12.5px] text-muted">
          {item.ticketNumber} · {caseParty(item)} · {item.category} · {statusLabel(item.status)} ·{" "}
          {item.assigneeName || "Unassigned"}
        </Text>
        {failure ? (
          <Text className="mt-3 text-[13.5px] font-bold text-rose">
            {problemMessage(failure, "Could not update this case")}
          </Text>
        ) : null}
        <Stack className="mt-4 gap-3">
          {(item.messages ?? []).map((message) => (
            <Box key={message.id} className="rounded-sm bg-wash px-3 py-2">
              <Text className="text-[12px] font-bold text-ink-2">
                {message.authorName || "Support"}
              </Text>
              <Text className="text-[11px] text-muted">{displayDateTime(message.createdAt)}</Text>
              {message.hasImage ? <MessageImage messageId={message.id} /> : null}
              <Text className="text-[13.5px] text-ink">{message.body}</Text>
            </Box>
          ))}
        </Stack>
        {handler && item.status === "waiting" ? (
          <Button className="mt-4" onClick={() => void claim(item.id)}>
            Pick up
          </Button>
        ) : null}
        {handler && !resolved ? (
          <Stack className="mt-4 gap-2">
            <textarea
              aria-label="Message"
              placeholder="Write a message"
              value={text}
              onChange={(event) => setText(event.target.value)}
              className="min-h-16 w-full resize-y rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink"
            />
            <Box className="flex justify-end gap-2.5">
              <Button variant="ghost" onClick={() => void resolveCase(item.id)}>
                Mark resolved
              </Button>
              <Button disabled={!text.trim()} onClick={() => void send()}>
                Send
              </Button>
            </Box>
          </Stack>
        ) : null}
      </Box>
    </Stack>
  );
}
