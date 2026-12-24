import { useState } from "react";
import { Box, Button, Input, Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { Loaded } from "@/components/molecules/PageStates";
import { RecordLink } from "@/components/molecules/RecordLink";
import { Section } from "@/components/molecules/Section";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useFresh } from "@/libs/hooks/useFresh";
import { useLoad } from "@/libs/hooks/useLoad";
import { sentNotice } from "@/libs/utils/approvals/model";
import type { RiderWorkRates } from "@/libs/utils/riders/model";
import {
  amountField,
  parseWorkRates,
  ratesInvalid,
  stageFields,
  type StageFields,
} from "@/libs/utils/riders/workRatesForm";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { askForRates, fetchWorkRates, selectWorkRates } from "@/store/slices/riders";
import { RatesDialog } from "../RatesDialog";

type RateFields = { perOrder: string; perKm: string; stages: StageFields[] };

export function RiderWorkRatesCard() {
  const can = useCan();
  const editor = can("rider-rates:prepare");
  const dispatch = useAppDispatch();
  const rates = useFresh(useAppSelector(selectWorkRates));
  const reload = useLoad(() => dispatch(fetchWorkRates()));
  const action = useAction("Could not send this for approval");
  const { busy, error, notice, run, clear } = action;
  // null: nothing is typed, so the saved rates show. A refresh never replaces typed rates.
  const [typed, setTyped] = useState<RateFields | null>(null);
  const [invalid, setInvalid] = useState(false);
  // The dialog compares the new rates with the ones of now.
  const {
    asked,
    ask: openDialog,
    close,
    problem,
  } = useAsked<RiderWorkRates>(action, () => rates.data);

  function ask(fields: RateFields) {
    clear();
    const body = parseWorkRates(fields);
    setInvalid(!body);
    if (body) openDialog(body);
  }

  async function send(body: RiderWorkRates, reason: string) {
    const done = await run(() => dispatch(askForRates({ ...body, reason })).unwrap(), sentNotice);
    if (!done) return;
    close();
    setTyped(null);
  }

  return (
    <Section title="Partner pay rates">
      <Text className="text-[13px] text-muted">
        Per-order and per-km amounts appear on the delivery partner card. Leave one blank and the
        rider app shows a dash. Daily bonus stages pay from orders delivered that day. Each stage
        pays its own amount once the rider reaches that count, and a rider who reaches every stage
        earns the sum.
      </Text>
      <Loaded
        state={rates}
        loading="Loading rates"
        failed="Rates could not be loaded"
        onRetry={reload}
      >
        {(current) => {
          const fields = (current.approvalId ? null : typed) ?? {
            perOrder: amountField(current.perOrderRupees),
            perKm: amountField(current.perKmRupees),
            stages: stageFields(current.dailyBonuses),
          };
          const { perOrder, perKm, stages } = fields;
          // One request at a time. The server refuses a second one.
          const open = editor && !current.approvalId;
          function change(patch: Partial<RateFields>) {
            clear();
            setTyped({ ...fields, ...patch });
          }
          function editStage(index: number, patch: Partial<StageFields>) {
            change({
              stages: stages.map((stage, at) => (at === index ? { ...stage, ...patch } : stage)),
            });
          }
          return (
            <>
              {current.approvalId ? (
                <div className="mt-3">
                  <Notice tone="info">
                    New rates wait for approval. The rates below stay in use until then.{" "}
                    {current.mine || can("approvals:act") ? (
                      <RecordLink
                        to={`/approvals/${current.approvalId}`}
                        className="text-inherit underline"
                      >
                        Open request
                      </RecordLink>
                    ) : null}
                  </Notice>
                </div>
              ) : null}
              <fieldset disabled={!open} className="min-w-0">
                <Box className="mt-3 grid gap-3 sm:grid-cols-2">
                  <label className="grid gap-1">
                    <Text className="text-[12.5px] font-bold text-ink-2">Per order (₹)</Text>
                    <Input
                      inputMode="numeric"
                      aria-label="Per order rupees"
                      value={perOrder}
                      placeholder="Not set"
                      onChange={(event) => change({ perOrder: event.target.value })}
                    />
                    <Text className="text-[12.5px] text-muted">Shown as from ₹…</Text>
                  </label>
                  <label className="grid gap-1">
                    <Text className="text-[12.5px] font-bold text-ink-2">
                      Per km after 2 km (₹)
                    </Text>
                    <Input
                      inputMode="numeric"
                      aria-label="Per kilometre rupees"
                      value={perKm}
                      placeholder="Not set"
                      onChange={(event) => change({ perKm: event.target.value })}
                    />
                    <Text className="text-[12.5px] text-muted">Shown as + ₹…/km</Text>
                  </label>
                </Box>
                <Box className="mt-4 grid gap-2">
                  <Text className="text-[12.5px] font-bold text-ink-2">Daily bonus stages</Text>
                  {stages.length === 0 ? (
                    <Text className="text-[12.5px] text-muted">
                      No stages. A rider earns no daily bonus.
                    </Text>
                  ) : (
                    stages.map((stage, index) => (
                      <Box key={index} className="grid items-end gap-2 sm:grid-cols-[1fr_1fr_auto]">
                        <label className="grid gap-1">
                          <Text className="text-[12.5px] text-muted">Orders in a day</Text>
                          <Input
                            inputMode="numeric"
                            aria-label={`Orders for stage ${index + 1}`}
                            value={stage.orders}
                            onChange={(event) => editStage(index, { orders: event.target.value })}
                          />
                        </label>
                        <label className="grid gap-1">
                          <Text className="text-[12.5px] text-muted">Bonus (₹)</Text>
                          <Input
                            inputMode="numeric"
                            aria-label={`Bonus rupees for stage ${index + 1}`}
                            value={stage.rupees}
                            onChange={(event) => editStage(index, { rupees: event.target.value })}
                          />
                        </label>
                        {open ? (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            onClick={() =>
                              change({ stages: stages.filter((_, at) => at !== index) })
                            }
                          >
                            Remove stage {index + 1}
                          </Button>
                        ) : null}
                      </Box>
                    ))
                  )}
                  {open ? (
                    <Button
                      type="button"
                      variant="line"
                      size="sm"
                      className="justify-self-start"
                      onClick={() => change({ stages: [...stages, { orders: "", rupees: "" }] })}
                    >
                      Add stage
                    </Button>
                  ) : null}
                </Box>
              </fieldset>
              <div className="mt-3 grid justify-items-start gap-3">
                {invalid ? <Notice tone="bad">{ratesInvalid}</Notice> : null}
                {problem ? <Notice tone="bad">{problem}</Notice> : null}
                <div role="status">{notice ? <Notice tone="good">{notice}</Notice> : null}</div>
                {open ? (
                  <Button type="button" onClick={() => ask(fields)}>
                    Send for approval
                  </Button>
                ) : null}
              </div>
              {asked ? (
                <RatesDialog
                  current={current}
                  next={asked}
                  busy={busy}
                  error={error}
                  onClose={close}
                  onConfirm={(reason) => void send(asked, reason)}
                />
              ) : null}
            </>
          );
        }}
      </Loaded>
    </Section>
  );
}
