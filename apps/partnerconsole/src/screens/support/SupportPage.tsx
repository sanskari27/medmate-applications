import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { problemMessage } from "@/libs/utils/problemMessage";
import { asyncView } from "@/libs/types/asyncState";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { Box, Stack, Text } from "@medmate/ui";
import { PageBar } from "@/components/molecules/PageBar";
import { IconChat, IconMail } from "@/components/atoms/Icon";
import { ChatDialog } from "./components/ChatDialog";
import { ChatPanel } from "./components/ChatPanel";
import { ContactCard } from "./components/ContactCard";
import { FaqList } from "./components/FaqList";
import { TicketDialog } from "./components/TicketDialog";
import { TicketList } from "./components/TicketList";
import { type CasePage, type SupportCase } from "@/libs/utils/supportUtils/model";
import {
  createCaseRequest,
  loadCases,
  loadFaqs,
  selectCases,
  selectFaqs,
  selectSupportSave,
  selectSupportTicketTotal,
  selectSupportTickets,
} from "@/store/slices/support";
import { useSupportStream } from "./useSupportStream";

export function SupportPage() {
  useSupportStream();
  const { caseId } = useParams();
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const faqs = asyncView(useAppSelector(selectFaqs));
  const [page, setPage] = useState(1);
  const cases = asyncView(useAppSelector(selectCases));
  useEffect(() => {
    void dispatch(loadFaqs());
  }, [dispatch]);
  useEffect(() => {
    void dispatch(loadCases({ page, size: 25 }));
  }, [dispatch, page]);
  const packet = cases.data as CasePage | SupportCase[] | undefined;
  const tickets = useAppSelector(selectSupportTickets);
  const ticketTotal = useAppSelector(selectSupportTicketTotal);
  const createState = asyncView(useAppSelector(selectSupportSave));
  const [ticketOpen, setTicketOpen] = useState(false);
  const [chatOpen, setChatOpen] = useState(false);
  const [openId, setOpenId] = useState<string | null | undefined>(undefined);
  const failure = faqs.error ?? cases.error ?? createState.error;
  const items = faqs.data ?? [];
  const currentOpen = openId === undefined ? (items[0]?.id ?? null) : openId;

  async function submit(body: {
    kind: "ticket" | "chat";
    subject: string;
    category?: string;
    details?: string;
  }) {
    const created = await dispatch(createCaseRequest(body)).unwrap();
    setTicketOpen(false);
    setChatOpen(false);
    navigate(`/support/${created.id}`);
  }

  if (faqs.isLoading || cases.isLoading) {
    return <Text className="text-[13.5px] text-muted">Loading support</Text>;
  }

  return (
    <Stack className="mx-auto w-full gap-4">
      {failure ? (
        <Text className="text-[13.5px] font-bold text-rose">
          {problemMessage(failure, "Could not load support")}
        </Text>
      ) : null}
      <Box className="grid grid-cols-2 gap-4 max-[767px]:grid-cols-1">
        <ContactCard
          icon={<IconChat size={18} />}
          title="Live chat"
          detail="A support person joins the chat"
          action="Start chat"
          onClick={() => setChatOpen(true)}
        />
        <ContactCard
          icon={<IconMail size={18} />}
          title="Email us"
          detail="support@nammamedmate.com"
          action="Email"
          href="mailto:support@nammamedmate.com"
        />
      </Box>
      <Box className="grid grid-cols-[1.5fr_1fr] gap-4 max-[767px]:grid-cols-1">
        <FaqList
          items={items}
          openId={currentOpen}
          onToggle={(id) => setOpenId(currentOpen === id ? null : id)}
        />
        <Box>
          <TicketList
            items={tickets}
            onRaise={() => setTicketOpen(true)}
            onOpen={(id) => navigate(`/support/${id}`)}
          />
          <PageBar
            page={Array.isArray(packet) ? 1 : (packet?.page ?? page)}
            size={Array.isArray(packet) ? 25 : (packet?.size ?? 25)}
            total={ticketTotal}
            onPage={setPage}
          />
        </Box>
      </Box>
      {ticketOpen ? (
        <TicketDialog
          onClose={() => setTicketOpen(false)}
          onSubmit={(subject, category, details) =>
            void submit({ kind: "ticket", subject, category, details })
          }
        />
      ) : null}
      {chatOpen ? (
        <ChatDialog
          onClose={() => setChatOpen(false)}
          onSubmit={(subject) => void submit({ kind: "chat", subject })}
        />
      ) : null}
      {caseId ? <ChatPanel caseId={caseId} onClose={() => navigate("/support")} /> : null}
    </Stack>
  );
}
