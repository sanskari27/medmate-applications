import { type DataTableColumn, Text } from "@medmate/ui";
import { partsColumns } from "@/components/molecules/partsColumns";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import type { Entry, Parts } from "@/libs/types/payouts";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { entryLabel } from "@/libs/utils/payouts/model";

type Line = { id: string; parts: Parts; entry?: Entry };

/** 12 AC-9: each order, return and correction of one amount, and the sum of them as last line. */
export function EntryTable({
  caption,
  entries,
  sum,
  pharmacyId,
  more = [],
}: {
  caption: string;
  entries: Entry[];
  sum: Parts;
  pharmacyId: string;
  /** Extra columns, such as what can be done with an entry. */
  more?: DataTableColumn<Entry>[];
}) {
  const lines: Line[] = [
    ...entries.map((entry) => ({ id: entry.id, parts: entry.parts, entry })),
    { id: "sum", parts: sum },
  ];
  const columns: DataTableColumn<Line>[] = [
    {
      key: "entry",
      header: "Entry",
      cellClassName: "min-w-[170px]",
      render: ({ entry }) =>
        entry ? (
          <>
            {entryLabel(entry.kind)}{" "}
            <RecordLink
              to={`/payouts/shops/${pharmacyId}/orders/${entry.payoutId}`}
              className="font-mono"
            >
              {shortId(entry.orderId)}
            </RecordLink>
            {entry.reason ? (
              <Text className="text-[12.5px] text-muted">
                {[entry.reason, entry.note].filter(Boolean).join(". ")}
              </Text>
            ) : null}
            {Number(entry.medmateDiscount) > 0 ? (
              <Text className="text-[12.5px] text-muted">
                MedMate pays a discount of {money(entry.medmateDiscount)}
              </Text>
            ) : null}
          </>
        ) : (
          <b className="text-ink">Together</b>
        ),
    },
    {
      key: "at",
      header: "Date",
      cellClassName: "whitespace-nowrap",
      render: ({ entry }) =>
        entry ? <time dateTime={entry.at}>{formatWhen(entry.at)}</time> : null,
    },
    ...partsColumns<Line>((line) => line.parts),
    ...more.map((column): DataTableColumn<Line> => ({
      key: column.key,
      header: column.header,
      align: column.align,
      render: ({ entry }) => (entry ? column.render(entry) : null),
    })),
  ];
  return <PlainTable caption={caption} columns={columns} rows={lines} rowKey={(line) => line.id} />;
}
