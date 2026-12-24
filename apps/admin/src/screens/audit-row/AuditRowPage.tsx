import { useParams } from "react-router-dom";
import { Text } from "@medmate/ui";
import { CopyText } from "@/components/molecules/CopyText";
import { Notice } from "@/components/molecules/Notice";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import { AuditRecord, LoadedRecord, RecordPage } from "@/components/organisms";
import { useLoad } from "@/libs/hooks/useLoad";
import type { AuditDetail } from "@/libs/types/audit";
import { actionLabel, changes, markLabel, rolesLabel } from "@/libs/utils/audit/model";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchAuditRow, selectAuditRow } from "@/store/slices/audit";

const BACK = { to: "/audit", label: "Audit log" };

export function AuditRowPage() {
  const { auditId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectAuditRow);
  const reload = useLoad(() => dispatch(fetchAuditRow(auditId)), auditId);
  return (
    <LoadedRecord
      title="Change"
      back={BACK}
      state={detail}
      arg={auditId}
      loading="Loading change"
      failed="Could not open this row"
      onRetry={reload}
    >
      {(data) => <AuditRecordPage detail={data} />}
    </LoadedRecord>
  );
}

function AuditRecordPage({ detail }: { detail: AuditDetail }) {
  const { row } = detail;
  const lines = changes(detail.before, detail.after, detail.names);
  return (
    <RecordPage
      title={actionLabel(row.action)}
      back={BACK}
      sub={`${row.person} · ${displayDateTime(row.at)}`}
      warnings={
        row.phase === "started" ? (
          <Notice tone="info">
            This row was written before the change. A second row says how the change ended.
          </Notice>
        ) : row.phase === "failed" ? (
          <Notice tone="warn">This change failed. The catalogue did not take it.</Notice>
        ) : null
      }
      aside={
        <Section title="Trace">
          <FactList
            items={[
              ["Request id", detail.requestId],
              ["Network address", detail.networkAddress],
              [
                "Approval",
                detail.approvalId && (
                  <RecordLink to={`/approvals/${detail.approvalId}`} right="approvals:act">
                    {detail.approvalId}
                  </RecordLink>
                ),
              ],
              ["Bulk id", detail.bulkId],
              ["Mark", row.mark && markLabel(row.mark)],
            ]}
          />
        </Section>
      }
    >
      <Section title="Change">
        <FactList
          columns={2}
          items={[
            ["Record", <AuditRecord row={row} />],
            ["Record id", <CopyText name="record id" text={row.recordId} />],
            ["Person", [row.person, rolesLabel(row)].filter(Boolean).join(" · ")],
            ["Reason code", row.reasonLabel],
            ["Reason", row.reason],
          ]}
        />
      </Section>
      <Section title="Before and after" flush={lines.length > 0}>
        {lines.length > 0 ? (
          <PlainTable
            caption="Before and after"
            columns={[
              { key: "field", header: "Field", render: (line) => line.field },
              {
                key: "before",
                header: "Before",
                cellClassName: "break-words whitespace-pre-wrap",
                render: (line) => line.before,
              },
              {
                key: "after",
                header: "After",
                cellClassName: "break-words whitespace-pre-wrap",
                render: (line) => line.after,
              },
            ]}
            rows={lines}
            rowKey={(line) => line.field}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">No values are stored for this action.</Text>
        )}
      </Section>
    </RecordPage>
  );
}
