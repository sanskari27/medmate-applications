import { Freshness } from "@/components/molecules/Freshness";
import { RecordLink } from "@/components/molecules/RecordLink";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { Page } from "@/components/organisms";
import { useLoad } from "@/libs/hooks/useLoad";
import type { ChannelCount, ChannelHealth } from "@/libs/types/messages";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { CHANNELS, channelStatus } from "@/libs/utils/messages/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchChannels, selectChannels } from "@/store/slices/messages";

const REFRESH = 60_000;

function count({ sent, failed, failedPercent }: ChannelCount) {
  return (
    <>
      <span className="block">{sent} sent</span>
      <span className="block whitespace-nowrap">
        {failed} failed{failedPercent === null ? "" : ` (${failedPercent}%)`}
      </span>
    </>
  );
}

/** On a small screen the time goes below the day. */
function dayAndTime(at: string) {
  const [day, time] = displayDateTime(at).split(", ");
  return (
    <>
      <span className="whitespace-nowrap">{day},</span>{" "}
      <span className="whitespace-nowrap">{time}</span>
    </>
  );
}

const number = {
  headerClassName: "text-right",
  cellClassName: "text-right tabular-nums",
};

const columns = [
  {
    key: "channel",
    header: "Channel",
    render: (row: ChannelHealth) => (
      <>
        <span className="font-semibold">{CHANNELS[row.channel]}</span>
        <span className="block text-[12.5px] whitespace-nowrap">
          <RecordLink
            to={`/messages?channel=${row.channel}&state=failed`}
            aria-label={`Failed ${CHANNELS[row.channel]} messages`}
          >
            Failed messages
          </RecordLink>
        </span>
      </>
    ),
  },
  {
    key: "state",
    header: "State",
    render: (row: ChannelHealth) => {
      const { label, tone, note } = channelStatus(row);
      return (
        <>
          <StatusPill tone={tone} label={label} />
          {note ? <span className="mt-1 block text-[12.5px] text-muted">{note}</span> : null}
        </>
      );
    },
  },
  {
    key: "last15",
    header: "Last 15 minutes",
    ...number,
    render: (row: ChannelHealth) => count(row.last15),
  },
  {
    key: "last24",
    header: "Last 24 hours",
    ...number,
    render: (row: ChannelHealth) => count(row.last24),
  },
  {
    key: "waiting",
    header: "Waiting",
    ...number,
    render: (row: ChannelHealth) => row.waiting,
  },
  {
    key: "success",
    header: "Last success",
    render: (row: ChannelHealth) => (row.lastSuccessAt ? dayAndTime(row.lastSuccessAt) : "—"),
  },
];

export function ChannelsPage() {
  const dispatch = useAppDispatch();
  const channels = useAppSelector(selectChannels);
  const reload = useLoad(() => dispatch(fetchChannels()), undefined, REFRESH);

  return (
    <Page title="Channel health" sub="Whether messages go out. This page loads again every minute.">
      <Section title="Channels" action={<Freshness state={channels} onRefresh={reload} />} flush>
        <Loaded
          state={channels}
          loading="Loading channels"
          failed="Could not load the channels"
          onRetry={reload}
        >
          {(rows) => (
            <PlainTable
              caption="channels"
              columns={columns}
              rows={rows}
              rowKey={(row) => row.channel}
            />
          )}
        </Loaded>
      </Section>
      <Section title="When SMS is down">
        <ol className="m-0 grid list-decimal gap-1.5 pl-5 text-[13.5px] text-ink-2">
          <li>Call the SMS provider.</li>
          <li>People who are signed in stay signed in. Do not end their sessions.</li>
          <li>Pharmacies sign in with their PIN.</li>
          <li>The delivery code is shown in the customer&apos;s app and needs no SMS.</li>
        </ol>
      </Section>
    </Page>
  );
}
