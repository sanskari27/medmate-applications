import { ApprovalDialog } from "@/components/molecules/ApprovalDialog";
import { FactList } from "@/components/molecules/Section";
import { money } from "@/libs/utils/orders/model";
import type { RiderWorkRates } from "@/libs/utils/riders/model";

function amount(value: string | null) {
  return value == null ? "Not set" : money(value);
}

function stages(rates: RiderWorkRates) {
  const lines = rates.dailyBonuses.map(
    (stage) => `${stage.orderCount} orders: ${money(stage.bonusRupees)}`,
  );
  return lines.join(", ") || "No stages";
}

export function RatesDialog({
  current,
  next,
  busy,
  error,
  onConfirm,
  onClose,
}: {
  current: RiderWorkRates;
  next: RiderWorkRates;
  busy: boolean;
  error: string | null;
  onConfirm: (reason: string) => void;
  onClose: () => void;
}) {
  const change = (before: string, after: string) => `Now ${before}. New ${after}.`;
  return (
    <ApprovalDialog
      action={{ type: "rider.rates" }}
      title="Send new partner pay rates for approval?"
      busy={busy}
      error={error}
      onConfirm={onConfirm}
      onClose={onClose}
    >
      <p className="m-0">This changes what delivery partners are shown and paid.</p>
      <FactList
        items={[
          ["Per order", change(amount(current.perOrderRupees), amount(next.perOrderRupees))],
          ["Per km after 2 km", change(amount(current.perKmRupees), amount(next.perKmRupees))],
          ["Daily bonus stages", change(stages(current), stages(next))],
        ]}
      />
    </ApprovalDialog>
  );
}
