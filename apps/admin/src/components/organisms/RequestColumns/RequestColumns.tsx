import { type DataTableColumn, Text } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { ApprovalRequest } from "@/libs/types/approvals";
import { receiverTarget, stateView } from "@/libs/utils/approvals/model";
import { formatWhen, money } from "@/libs/utils/orders/model";

/** Who gets the money, as a link for a role that can open the page. */
export function Receiver({ row }: { row: ApprovalRequest }) {
  const target = receiverTarget(row);
  if (!row.receiver || !target) return row.receiver ?? "—";
  return <RecordLink {...target}>{row.receiver}</RecordLink>;
}

/** For the lists of requests. With `mine`, the person who asked is left out. */
export function requestColumns(mine: boolean): DataTableColumn<ApprovalRequest>[] {
  const person: DataTableColumn<ApprovalRequest> = {
    key: "person",
    header: "Asked by",
    render: (row) => row.askedBy ?? "—",
  };
  return [
    {
      key: "request",
      header: "Request",
      cellClassName: "min-w-[180px]",
      render: (row) => <RecordLink to={`/approvals/${row.id}`}>{row.title}</RecordLink>,
    },
    {
      key: "state",
      header: "State",
      cellClassName: "min-w-[200px]",
      render: (row) => (
        <>
          <StatusPill {...stateView(row.state)} />
          {row.state === "waiting" ? (
            <Text className="mt-0.5 text-[12.5px] whitespace-nowrap text-muted">
              <Age since={row.askedAt} />
              {row.runsAt ? (
                <time dateTime={row.runsAt} className="block">
                  Runs by itself on {formatWhen(row.runsAt)}
                </time>
              ) : null}
            </Text>
          ) : (
            <Text className="mt-0.5 text-[12.5px] text-muted">
              {[row.decidedBy, formatWhen(row.decidedAt!)].filter(Boolean).join(", ")}
            </Text>
          )}
          {row.note ? <Text className="text-[12.5px] text-muted">{row.note}</Text> : null}
        </>
      ),
    },
    { key: "receiver", header: "Goes to", render: (row) => <Receiver row={row} /> },
    {
      key: "amount",
      header: "Amount",
      align: "right",
      cellClassName: "font-semibold whitespace-nowrap tabular-nums text-ink",
      render: (row) => money(row.amount),
    },
    ...(mine ? [] : [person]),
    {
      key: "asked",
      header: "Asked",
      cellClassName: "whitespace-nowrap",
      render: (row) => <time dateTime={row.askedAt}>{formatWhen(row.askedAt)}</time>,
    },
  ];
}
