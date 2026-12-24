import { useState } from "react";
import { Text } from "@medmate/ui";
import { FilterTabs } from "@/components/molecules/Filters";
import { Loaded } from "@/components/molecules/PageStates";
import { FactList, Section } from "@/components/molecules/Section";
import { useLoad } from "@/libs/hooks/useLoad";
import type { PharmacyInsights } from "@/libs/types/pharmacy";
import { money } from "@/libs/utils/orders/model";
import { formatWhen } from "@/libs/utils/pharmacy/ownerModel";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchInsights, selectPharmacyInsights } from "@/store/slices/pharmacies";

const RANGES = [
  { value: "7d", label: "7 days" },
  { value: "30d", label: "30 days" },
  { value: "12m", label: "12 months" },
] as const;

function count(value: number) {
  return String(value);
}

function ActivityBody({ insights }: { insights: PharmacyInsights }) {
  const today = insights.commercial.today;
  const month = insights.commercial.month;
  const window = insights.commercial.window;
  const stock = insights.stock;
  const people = insights.people;
  return (
    <>
      <Section title="Today">
        <FactList
          columns={4}
          items={[
            ["Net sales", money(today.netSales)],
            ["Bills", count(today.bills)],
            ["Average bill", money(today.averageBill)],
            ["Units", count(today.units)],
            ["Cash", money(today.cash)],
            ["Credit", money(today.credit)],
            ["Returns", money(today.returns)],
            ["Return documents", count(today.returnCount)],
          ]}
        />
      </Section>
      <Section title="This month">
        <FactList
          columns={4}
          items={[
            ["Net sales", money(month.netSales)],
            ["Purchases", money(month.purchases)],
            ["Expenses", money(month.expenses)],
            ["Net profit", money(month.netProfit)],
          ]}
        />
      </Section>
      <Section title={`${formatWhen(insights.from)} to ${formatWhen(insights.to)}`}>
        <FactList
          columns={4}
          items={[
            ["Net sales", money(window.netSales)],
            ["Bills", count(window.bills)],
            ["Average bill", money(window.averageBill)],
            ["Units", count(window.units)],
            ["Cash sales", money(window.cash)],
            ["Credit sales", money(window.creditSales)],
            ["Collected cash", money(window.collected.cash)],
            ["Collected UPI", money(window.collected.upi)],
            ["Collected card", money(window.collected.card)],
            ["Taxable sales", money(window.taxable)],
            ["COGS", money(window.cogs)],
            ["Gross profit", money(window.gross)],
            ["Margin", `${window.margin}%`],
            ["Expenses", money(window.expenses)],
            ["Net profit", money(window.netProfit)],
            ["Returns", money(window.returns)],
            ["Return documents", count(window.returnCount)],
            ["Return rate", `${window.returnRate}%`],
            ["Outward GST", money(window.gst.outward)],
            ["Purchase GST", money(window.gst.inward)],
            [
              window.gst.position === "credit" ? "Net GST credit" : "Net GST payable",
              money(window.gst.amount),
            ],
            ["Open credit bills", count(window.dues.bills)],
            ["Credit outstanding", money(window.dues.outstanding)],
            ["Distributor outstanding", money(window.distributorOutstanding)],
            ["Last sale", window.lastSale ? formatWhen(window.lastSale) : "—"],
            ["Last purchase", window.lastPurchase ? formatWhen(window.lastPurchase) : "—"],
          ]}
        />
      </Section>
      <Section title="Credit ageing">
        <ul className="grid gap-1">
          {window.dues.buckets.map((bucket) => (
            <li key={bucket.bucket} className="flex justify-between gap-3">
              <Text className="text-[13.5px]">{bucket.bucket}</Text>
              <Text className="text-[13.5px]">
                {bucket.bills} · {money(bucket.amount)}
              </Text>
            </li>
          ))}
        </ul>
      </Section>
      <Section title="Top expenses">
        {window.topExpenses.length === 0 ? (
          <Text className="text-[13.5px] text-muted">None in this period.</Text>
        ) : (
          <ul className="grid gap-1">
            {window.topExpenses.map((expense) => (
              <li key={expense.category} className="flex justify-between gap-3">
                <Text className="text-[13.5px]">{expense.category}</Text>
                <Text className="text-[13.5px]">{money(expense.amount)}</Text>
              </li>
            ))}
          </ul>
        )}
      </Section>
      <Section title="Stock">
        <FactList
          columns={4}
          items={[
            ["Products", count(stock.products)],
            ["Batches", count(stock.batches)],
            ["Stock at cost", money(stock.cost)],
            ["Stock at retail", money(stock.retail)],
            ["Low stock", count(stock.low)],
            ["Out of stock", count(stock.out)],
            ["Expiring in 4 months", count(stock.expiring)],
            ["Expiring value", money(stock.expiringValue)],
            ["Expired quantity", count(stock.expiredQty)],
            ["Expired value", money(stock.expiredValue)],
            ["Prescription required", `${stock.prescriptionShare}%`],
            ["Racks in use", count(stock.racksInUse)],
            ["Empty racks", count(stock.emptyRacks)],
          ]}
        />
      </Section>
      <Section title="People">
        <FactList
          columns={4}
          items={[
            ["Login staff", count(people.staff.count)],
            ["Disabled staff", count(people.staff.disabled)],
            ["Active employees", count(people.employees.active)],
            ["Inactive employees", count(people.employees.inactive)],
            ["Full-time", count(people.employees.fullTime)],
            ["Part-time", count(people.employees.partTime)],
            ["Contract", count(people.employees.contract)],
            ["Buyers", count(people.patients.buyers)],
            ["Repeat buyers", count(people.patients.repeat)],
            ["Consented profiles", count(people.patients.consented)],
            ["Points redeemed", count(people.crm.pointsRedeemed)],
            ["Campaigns", count(people.crm.campaigns)],
            ["Campaign reach", count(people.crm.reach)],
            ["Average rating", people.crm.rating ?? "—"],
            ["Average NPS", people.crm.nps ?? "—"],
            ["Percent offers", count(people.offers.percent)],
            ["Flat offers", count(people.offers.flat)],
            ["Lines with an offer", count(people.offers.stampedLines)],
          ]}
        />
      </Section>
      <Section title="Staff permissions">
        {people.staff.members.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No login staff.</Text>
        ) : (
          <ul className="grid gap-1">
            {people.staff.members.map((member) => (
              <li key={member.name} className="flex justify-between gap-3">
                <Text className="text-[13.5px]">
                  {member.name}
                  {member.disabled ? " · disabled" : ""}
                </Text>
                <Text className="text-[13.5px]">{member.permissions}</Text>
              </li>
            ))}
          </ul>
        )}
      </Section>
      <Section title="Reminders">
        <ul className="grid gap-1">
          {people.crm.reminders.map((reminder) => (
            <li key={reminder.kind} className="flex justify-between gap-3">
              <Text className="text-[13.5px]">{reminder.kind}</Text>
              <Text className="text-[13.5px]">{reminder.count}</Text>
            </li>
          ))}
        </ul>
      </Section>
      <Section title="Support cases">
        {insights.cases.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No cases for this pharmacy.</Text>
        ) : (
          <ul className="grid gap-3">
            {insights.cases.map((item) => (
              <li key={item.ticketNumber}>
                <Text className="text-[13.5px] font-bold">
                  #{item.ticketNumber} · {item.category} · {item.status}
                </Text>
                <Text className="text-[13.5px] text-muted">
                  {item.assignee.trim() ? item.assignee : "Unassigned"} · opened{" "}
                  {formatWhen(item.createdAt)}
                  {item.resolvedAt ? ` · resolved ${formatWhen(item.resolvedAt)}` : ""}
                </Text>
              </li>
            ))}
          </ul>
        )}
      </Section>
    </>
  );
}

export function PharmacyActivity({ pharmacyId }: { pharmacyId: string }) {
  const [range, setRange] = useState<(typeof RANGES)[number]["value"]>("30d");
  const dispatch = useAppDispatch();
  const insights = useAppSelector(selectPharmacyInsights);
  const arg = { id: pharmacyId, range };
  const reload = useLoad(() => dispatch(fetchInsights(arg)), arg);
  return (
    <>
      <FilterTabs label="Activity period" value={range} options={RANGES} onChange={setRange} />
      <Loaded
        state={insights}
        arg={arg}
        loading="Loading activity"
        failed="Could not load pharmacy activity"
        onRetry={reload}
      >
        {(data) => (
          <div className="grid gap-4">
            <ActivityBody insights={data} />
          </div>
        )}
      </Loaded>
    </>
  );
}
