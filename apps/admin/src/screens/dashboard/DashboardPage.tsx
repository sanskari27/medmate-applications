import { type DataTableColumn, Text } from "@medmate/ui";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import { Page } from "@/components/organisms";
import { useLoad } from "@/libs/hooks/useLoad";
import type { InsightCount, InsightRank } from "@/libs/types/pharmacy";
import { money } from "@/libs/utils/orders/model";
import { statusLabel } from "@/libs/utils/pharmacy/ownerModel";
import { codeLabel } from "@/libs/utils/codeLabel";
import { useAppDispatch, useAppSelector } from "@/store";
import { useAuthState } from "@/store/slices/auth";
import { fetchFleet, selectFleetStats, selectPharmacyFleet } from "@/store/slices/pharmacies";
import { fleetSections } from "./fleetSections";

function pharmacyLink(row: { pharmacyId: string; name: string }) {
  return (
    <RecordLink to={`/pharmacies/${row.pharmacyId}`} right="pharmacies:read">
      {row.name}
    </RecordLink>
  );
}

function Table<Row>({
  title,
  rows,
  columns,
  rowKey,
  count,
}: {
  title: string;
  rows: Row[];
  columns: DataTableColumn<Row>[];
  rowKey: (row: Row) => string;
  count?: number;
}) {
  return (
    <Section
      title={title}
      flush
      action={count === undefined ? null : <Text className="text-[13.5px] font-bold">{count}</Text>}
    >
      {rows.length === 0 ? (
        <Text className="p-4 text-[13.5px] text-muted">None yet.</Text>
      ) : (
        <PlainTable caption={title} columns={columns} rows={rows} rowKey={rowKey} />
      )}
    </Section>
  );
}

function Counts({
  title,
  rows,
  name = (label) => label,
}: {
  title: string;
  rows: InsightCount[];
  name?: (label: string) => string;
}) {
  return (
    <Table
      title={title}
      rows={rows}
      rowKey={(row) => row.label}
      columns={[
        { key: "label", header: "Name", render: (row) => name(row.label) },
        {
          key: "count",
          header: "Pharmacies",
          align: "right",
          cellClassName: "tabular-nums",
          render: (row) => row.count,
        },
      ]}
    />
  );
}

function Ranks({
  title,
  value,
  rows,
  show = (amount) => amount,
}: {
  title: string;
  value: string;
  rows: InsightRank[];
  show?: (amount: string) => string;
}) {
  return (
    <Table
      title={title}
      rows={rows}
      rowKey={(row) => row.pharmacyId}
      columns={[
        { key: "name", header: "Pharmacy", render: pharmacyLink },
        {
          key: "value",
          header: value,
          align: "right",
          cellClassName: "tabular-nums",
          render: (row) => show(row.value),
        },
      ]}
    />
  );
}

export function DashboardPage() {
  const dispatch = useAppDispatch();
  const fleet = useAppSelector(selectPharmacyFleet);
  const stats = useAppSelector(selectFleetStats);
  const account = useAuthState().session?.account;
  const reload = useLoad(() => dispatch(fetchFleet()));
  const sections = fleetSections({
    accountType: account?.accountType ?? "staff",
    subtypes: account?.subtypes ?? [],
    rights: account?.rights,
  });
  const anySection = Object.values(sections).some(Boolean);

  return (
    <Page title="Pharmacy fleet">
      <Loaded
        state={fleet}
        loading="Loading pharmacies"
        failed="Could not load pharmacies"
        onRetry={reload}
      >
        {({ board }) => (
          <div className="grid grid-cols-[minmax(0,1fr)] gap-4">
            {!anySection ? (
              <Text className="text-[13.5px] text-muted">No fleet stats for this role.</Text>
            ) : null}
            {sections.status ? (
              <Section title="Status">
                <FactList
                  columns={4}
                  items={[
                    ["Pharmacies", stats!.total],
                    ["Approved", stats!.approved],
                    ["Compliance review", stats!.pendingCompliance],
                    ["Final review", stats!.pendingAdmin],
                    ["Rejected", stats!.rejected],
                    ["Other", stats!.other],
                    ["Days to submit", stats!.daysToSubmit],
                    ["Open support cases", stats!.openSupport],
                    ["Quiet outlets", stats!.dormant],
                  ]}
                />
              </Section>
            ) : null}
            {sections.growth ? (
              <Section title="Feature adoption">
                <FactList
                  columns={4}
                  items={[
                    ["Online orders", stats!.onlineOrders],
                    ["Self-order kiosk", stats!.kiosk],
                    ["e-Invoicing", stats!.eInvoicing],
                    ["Loose selling", stats!.looseSelling],
                    ["Low-stock alerts", stats!.lowStockAlerts],
                  ]}
                />
              </Section>
            ) : null}
            <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-4 min-[900px]:grid-cols-2 xl:grid-cols-3">
              {sections.compliance || sections.status ? (
                <Counts title="Verification" rows={board.byStatus} name={statusLabel} />
              ) : null}
              {sections.clinical || sections.growth ? (
                <Counts title="Pharmacy type" rows={board.byType} name={codeLabel} />
              ) : null}
              {sections.growth ? <Counts title="City" rows={board.byCity} /> : null}
              {sections.compliance ? (
                <Counts title="Registration" rows={board.byRegistration} name={codeLabel} />
              ) : null}
              {sections.money ? (
                <Ranks title="Highest payable" value="Payable" rows={board.payable} show={money} />
              ) : null}
              {sections.support ? (
                <Ranks title="Most open tickets" value="Open tickets" rows={board.tickets} />
              ) : null}
              {sections.support || sections.compliance ? (
                <Table
                  title="Approved with no sale since approval"
                  count={board.dormant}
                  rows={board.quiet}
                  rowKey={(row) => row.pharmacyId}
                  columns={[{ key: "name", header: "Pharmacy", render: pharmacyLink }]}
                />
              ) : null}
            </div>
          </div>
        )}
      </Loaded>
    </Page>
  );
}
