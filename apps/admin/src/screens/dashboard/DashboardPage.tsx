import { useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchFleet, selectFleetStats, selectPharmacyFleet } from "@/store/slices/pharmacies";
import { useAuthState } from "@/store/slices/auth";
import { Link } from "react-router-dom";
import { Button, Heading, Stack, Text } from "@medmate/ui";
import type { FleetBoard, InsightCount, InsightRank } from "@/libs/types/pharmacy";
import { problemMessage } from "@/libs/utils/problemMessage";
import { fleetSections } from "./fleetSections";

function Bars({ title, rows }: { title: string; rows: InsightCount[] }) {
  const max = Math.max(...rows.map((row) => row.count), 1);
  return (
    <section className="rounded-lg border border-line bg-paper px-3 py-3">
      <Heading level={3} className="text-[14px]">
        {title}
      </Heading>
      {rows.length === 0 ? (
        <Text className="mt-2 text-[13px] text-muted">None yet.</Text>
      ) : (
        <ul className="mt-2 grid gap-1.5">
          {rows.map((row) => (
            <li key={row.label}>
              <div className="mb-0.5 flex items-baseline justify-between gap-2">
                <Text className="truncate text-[12.5px]">{row.label}</Text>
                <Text className="text-[12.5px] font-bold tabular-nums">{row.count}</Text>
              </div>
              <div className="h-1.5 overflow-hidden rounded-full bg-wash">
                <div
                  className="h-full rounded-full bg-mid"
                  style={{ width: `${(row.count / max) * 100}%` }}
                />
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Ranks({ title, rows }: { title: string; rows: InsightRank[] }) {
  const max = Math.max(...rows.map((row) => Number(row.value)), 1);
  return (
    <section className="rounded-lg border border-line bg-paper px-3 py-3">
      <Heading level={3} className="text-[14px]">
        {title}
      </Heading>
      {rows.length === 0 ? (
        <Text className="mt-2 text-[13px] text-muted">None yet.</Text>
      ) : (
        <ol className="mt-2 grid gap-1.5">
          {rows.map((row) => (
            <li key={row.pharmacyId}>
              <div className="mb-0.5 flex items-baseline justify-between gap-2">
                <Button variant="link" asChild className="min-w-0 truncate text-[12.5px]">
                  <Link to={`/pharmacies/${row.pharmacyId}`}>{row.name}</Link>
                </Button>
                <Text className="shrink-0 text-[12.5px] font-bold tabular-nums">{row.value}</Text>
              </div>
              <div className="h-1.5 overflow-hidden rounded-full bg-wash">
                <div
                  className="h-full rounded-full bg-gold"
                  style={{ width: `${(Number(row.value) / max) * 100}%` }}
                />
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <Text as="span" variant="label">
        {label}
      </Text>
      <Text className="mt-0.5 text-[13.5px] font-bold tabular-nums">{value}</Text>
    </div>
  );
}

export function DashboardPage() {
  const dispatch = useAppDispatch();
  const fleet = useAppSelector(selectPharmacyFleet);
  const stats = useAppSelector(selectFleetStats);
  const account = useAuthState().session?.account;
  useEffect(() => {
    void dispatch(fetchFleet());
  }, [dispatch]);
  const sections = fleetSections({
    accountType: account?.accountType ?? "staff",
    subtypes: account?.subtypes ?? [],
  });
  const board: FleetBoard | null = stats?.body.board ?? null;
  const anySection = Object.values(sections).some(Boolean);

  return (
    <Stack className="gap-3">
      <Heading level={2} className="text-[22px]">
        Pharmacy fleet
      </Heading>
      {awaitingData(fleet) ? (
        <Text className="text-[13.5px] text-muted">Loading pharmacies</Text>
      ) : null}
      {fleet.status === "failed" ? (
        <Text className="text-[13.5px] font-bold text-rose">
          {problemMessage(fleet.error, "Could not load pharmacies")}
        </Text>
      ) : null}
      {board && stats ? (
        <>
          {!anySection ? (
            <Text className="text-[13.5px] text-muted">No fleet stats for this role.</Text>
          ) : null}
          {sections.status ? (
            <section className="rounded-lg border border-line bg-paper px-3 py-3">
              <Heading level={3} className="text-[14px]">
                Status
              </Heading>
              <dl className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-4 xl:grid-cols-6">
                <Stat label="Pharmacies" value={stats.total} />
                <Stat label="Approved" value={stats.approved} />
                <Stat label="Compliance review" value={stats.pendingCompliance} />
                <Stat label="Final review" value={stats.pendingAdmin} />
                <Stat label="Rejected" value={stats.rejected} />
                <Stat label="Other" value={stats.other} />
                <Stat label="Days to submit" value={stats.daysToSubmit} />
                <Stat label="Open support cases" value={stats.openSupport} />
                <Stat label="Quiet outlets" value={stats.dormant} />
              </dl>
            </section>
          ) : null}
          {sections.growth ? (
            <section className="rounded-lg border border-line bg-paper px-3 py-3">
              <Heading level={3} className="text-[14px]">
                Feature adoption
              </Heading>
              <dl className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-3 xl:grid-cols-5">
                <Stat label="Online orders" value={stats.onlineOrders} />
                <Stat label="Self-order kiosk" value={stats.kiosk} />
                <Stat label="e-Invoicing" value={stats.eInvoicing} />
                <Stat label="Loose selling" value={stats.looseSelling} />
                <Stat label="Low-stock alerts" value={stats.lowStockAlerts} />
              </dl>
            </section>
          ) : null}
          <div className="grid gap-3 min-[900px]:grid-cols-2 xl:grid-cols-3">
            {sections.compliance || sections.status ? (
              <Bars title="Verification" rows={board.byStatus} />
            ) : null}
            {sections.clinical || sections.growth ? (
              <Bars title="Pharmacy type" rows={board.byType} />
            ) : null}
            {sections.growth ? <Bars title="City" rows={board.byCity} /> : null}
            {sections.compliance ? <Bars title="Registration" rows={board.byRegistration} /> : null}
            {sections.money ? <Ranks title="Highest payable" rows={board.payable} /> : null}
            {sections.support ? <Ranks title="Most open tickets" rows={board.tickets} /> : null}
            {sections.support || sections.compliance ? (
              <section className="rounded-lg border border-line bg-paper px-3 py-3">
                <Heading level={3} className="text-[14px]">
                  Approved with no sale since approval
                </Heading>
                <Text className="mt-2 text-[13.5px] font-bold">{board.dormant}</Text>
                {board.quiet.length === 0 ? (
                  <Text className="mt-2 text-[13px] text-muted">None yet.</Text>
                ) : (
                  <ul className="mt-2 grid gap-1">
                    {board.quiet.map((pharmacy) => (
                      <li key={pharmacy.pharmacyId}>
                        <Button variant="link" asChild className="text-[12.5px]">
                          <Link to={`/pharmacies/${pharmacy.pharmacyId}`}>{pharmacy.name}</Link>
                        </Button>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            ) : null}
          </div>
        </>
      ) : null}
    </Stack>
  );
}
