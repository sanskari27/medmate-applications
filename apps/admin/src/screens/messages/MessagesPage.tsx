import { useState } from "react";
import { CopyText } from "@/components/molecules/CopyText";
import { FilterSelect, FilterTabs, SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { usePageLoad } from "@/libs/hooks/usePageLoad";
import type { MessageRow } from "@/libs/types/messages";
import { recordLabel, recordTarget, shortRecordId } from "@/libs/utils/audit/model";
import { displayDateTime, displayTime } from "@/libs/utils/dateUtils";
import {
  CHANNEL_OPTIONS,
  CHANNELS,
  MESSAGE_STATES,
  messageTypeLabel,
  typeFilter,
  typeOptions,
} from "@/libs/utils/messages/model";
import { isPerson, personalProblem } from "@/libs/utils/personSearch";
import { messagesService } from "@/services/messages";
import { useCan } from "@/store/slices/auth";

const PAGE_SIZE = 25;

const STATE_TABS = [
  { value: "", label: "All" },
  { value: "failed", label: "Failed" },
  { value: "waiting", label: "Waiting" },
  { value: "sent", label: "Sent" },
];

const second = "block text-[12.5px] text-muted";

function RecordOf({ row: { recordType, recordId } }: { row: MessageRow }) {
  if (!recordType || !recordId) return null;
  const text = `${recordLabel(recordType)} ${shortRecordId(recordId)}`;
  const target = recordTarget(recordType, recordId);
  return (
    <span className={second}>
      {/* The filter needs the full id. */}
      <CopyText name={`the full id of ${text}`} text={recordId}>
        {target ? (
          <RecordLink to={target.to} right={target.right}>
            {text}
          </RecordLink>
        ) : (
          text
        )}
      </CopyText>
    </span>
  );
}

const columns = [
  {
    key: "type",
    header: "Message",
    render: (row: MessageRow) => (
      <>
        <span className="font-semibold">{messageTypeLabel(row.type)}</span>
        <RecordOf row={row} />
      </>
    ),
  },
  {
    key: "receiver",
    header: "Receiver",
    render: (row: MessageRow) => (
      <>
        {row.receiver}
        <span className={second}>{CHANNELS[row.channel]}</span>
      </>
    ),
  },
  {
    key: "state",
    header: "State",
    render: (row: MessageRow) => (
      <>
        <StatusPill {...MESSAGE_STATES[row.state]} />
        {row.usedAt ? (
          <span className={`${second} whitespace-nowrap`}>
            Code used {displayTime(Date.parse(row.usedAt))}
          </span>
        ) : null}
      </>
    ),
  },
  {
    key: "error",
    header: "Error",
    render: (row: MessageRow) => (
      <div className="max-w-[320px] break-words">
        {row.error ?? "—"}
        {row.state === "waiting" && row.nextTryAt ? (
          <span className={second}>Next try at {displayTime(Date.parse(row.nextTryAt))}</span>
        ) : null}
      </div>
    ),
  },
  {
    key: "at",
    header: "Time",
    cellClassName: "whitespace-nowrap",
    render: (row: MessageRow) => <time dateTime={row.at}>{displayDateTime(row.at)}</time>,
  },
];

export function MessagesPage() {
  const clinical = useCan()("prescriptions:act");
  const view = useListView({ state: "", record: "", channel: "", type: "" }, ["state"]);
  // Personal data: it stays in the page, never in the address or in the store.
  const [phone, setPhone] = useState("");
  const filters = { ...view.filters, type: typeFilter(view.filters.type, clinical) };
  const query = { ...filters, phone, page: view.page, size: PAGE_SIZE };
  const { state: list, reload } = usePageLoad(
    messagesService.search,
    query,
    "Could not load the send log",
  );

  return (
    <Page
      title="Send log"
      sub="Every message of the system, the newest first. The text of a message and codes are never shown here."
    >
      <ListTable
        noun={["message", "messages"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        columns={columns}
        rowKey={(row) => row.id}
        failed="Could not load the send log"
        empty={{
          title: filters.state ? `No ${filters.state} messages` : "No messages yet",
          body: "Messages show here when the system sends them.",
        }}
        onRefresh={reload}
        view={{
          ...view,
          changed: view.changed || phone !== "",
          clear: () => {
            setPhone("");
            view.clear();
          },
        }}
        tabs={
          <FilterTabs
            label="State"
            value={filters.state}
            options={STATE_TABS}
            onChange={(state) => view.set({ state })}
          />
        }
        filters={
          <>
            <SearchField
              label="Phone number or email address"
              hint="The full number or address"
              value={phone}
              check={(text) =>
                isPerson(text) ? null : "Type the full phone number or email address."
              }
              onSearch={(value) => {
                setPhone(value);
                view.setPage(1);
              }}
            />
            <SearchField
              label="Record id"
              hint="Full id of the record"
              value={filters.record}
              check={personalProblem}
              onSearch={(record) => view.set({ record })}
            />
            <FilterSelect
              label="Channel"
              value={filters.channel}
              options={CHANNEL_OPTIONS}
              onChange={(channel) => view.set({ channel })}
            />
            <FilterSelect
              label="Message type"
              value={filters.type}
              options={typeOptions(clinical)}
              onChange={(type) => view.set({ type })}
            />
          </>
        }
      />
    </Page>
  );
}
