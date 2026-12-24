import { Button } from "@medmate/ui";
import { IconRefresh } from "@/components/atoms/Icon";
import type { AsyncState } from "@/libs/types/asyncState";
import { displayTime } from "@/libs/utils/dateUtils";

/** 04 rule 5: "Updated at" with a refresh button. */
export function Freshness({
  state,
  onRefresh,
}: {
  state: AsyncState<unknown>;
  onRefresh: () => void;
}) {
  const busy = state.status === "loading";
  return (
    <div className="flex items-center gap-2 text-[12.5px] whitespace-nowrap text-muted">
      {state.loadedAt ? <span>Updated {displayTime(state.loadedAt)} IST</span> : null}
      <Button type="button" variant="ghost" size="sm" aria-busy={busy} onClick={onRefresh}>
        <span className={busy ? "motion-safe:animate-spin" : undefined}>
          <IconRefresh size={14} />
        </span>
        Refresh
      </Button>
    </div>
  );
}
