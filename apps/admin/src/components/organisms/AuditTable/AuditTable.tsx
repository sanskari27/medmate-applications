import type { ComponentProps } from "react";
import type { DataTableColumn } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import type { AuditPage, AuditRow } from "@/libs/types/audit";
import {
  actionLabel,
  markLabel,
  phaseLabel,
  recordLabel,
  recordTarget,
  rolesLabel,
  shortRecordId,
} from "@/libs/utils/audit/model";
import { codedReason } from "@/libs/utils/codeLabel";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { ListTable } from "../ListTable";

const action: DataTableColumn<AuditRow> = {
  key: "action",
  header: "Action",
  render: (row) => (
    <>
      <RecordLink to={`/audit/${row.id}`}>{actionLabel(row.action)}</RecordLink>
      {row.mark ? (
        <span className="block text-[12.5px] text-muted">{markLabel(row.mark)}</span>
      ) : null}
      {phaseLabel(row.phase) ? (
        <span className="block text-[12.5px] text-muted">{phaseLabel(row.phase)}</span>
      ) : null}
    </>
  ),
};

const record: DataTableColumn<AuditRow> = {
  key: "record",
  header: "Record",
  cellClassName: "min-w-[150px]",
  render: (row) => <AuditRecord row={row} />,
};

const rest: DataTableColumn<AuditRow>[] = [
  {
    key: "person",
    header: "Person",
    render: (row) => (
      <>
        {row.person}
        {row.roles.length > 0 ? (
          <span className="block text-[12.5px] text-muted">{rolesLabel(row)}</span>
        ) : null}
      </>
    ),
  },
  {
    key: "at",
    header: "Time",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.at}>{displayDateTime(row.at)}</time>,
  },
  {
    key: "reason",
    header: "Reason",
    cellClassName: "min-w-[200px] break-words",
    render: (row) => codedReason(row) || "—",
  },
];

/** The kind of a record and its name, or the start of its id. A link when it has a page. */
export function AuditRecord({ row }: { row: AuditRow }) {
  const target = recordTarget(row.recordType, row.recordId);
  const text = row.recordName ?? shortRecordId(row.recordId);
  return (
    <>
      {recordLabel(row.recordType)}
      <span className="block text-[12.5px] text-muted">
        {target ? (
          <RecordLink to={target.to} right={target.right}>
            {text}
          </RecordLink>
        ) : (
          text
        )}
      </span>
    </>
  );
}

/** Changes by staff, newest first. The whole log names the record, the history of one does not. */
export function AuditTable({
  history = false,
  ...list
}: { history?: boolean } & Pick<
  ComponentProps<typeof ListTable<AuditRow, AuditPage>>,
  "state" | "arg" | "size" | "view" | "filters" | "bulk" | "empty" | "failed" | "onRefresh"
>) {
  return (
    <ListTable
      noun={["change", "changes"]}
      rows={(data: AuditPage) => data.rows}
      total={(data) => data.total}
      columns={history ? [action, ...rest] : [action, record, ...rest]}
      rowKey={(row) => row.id}
      rowTo={(row) => `/audit/${row.id}`}
      {...list}
    />
  );
}
