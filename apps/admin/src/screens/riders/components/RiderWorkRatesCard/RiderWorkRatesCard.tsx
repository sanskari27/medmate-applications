import { useEffect, useState } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchWorkRates,
  saveWorkRates,
  selectSaveWorkRates,
  selectWorkRates,
} from "@/store/slices/riders";
import { Box, Button, Heading, Input, Text } from "@medmate/ui";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  amountField,
  parseWorkRates,
  ratesInvalid,
  stageFields,
  type StageFields,
} from "@/libs/utils/riders/workRatesForm";

export function RiderWorkRatesCard() {
  const dispatch = useAppDispatch();
  const rates = useAppSelector(selectWorkRates);
  useEffect(() => {
    void dispatch(fetchWorkRates());
  }, [dispatch]);
  const saveState = useAppSelector(selectSaveWorkRates);
  const save = (arg: Parameters<typeof saveWorkRates>[0]) => dispatch(saveWorkRates(arg));
  const [perOrder, setPerOrder] = useState("");
  const [perKm, setPerKm] = useState("");
  const [stages, setStages] = useState<StageFields[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    if (!rates.data) return;
    setPerOrder(amountField(rates.data.perOrderRupees));
    setPerKm(amountField(rates.data.perKmRupees));
    setStages(stageFields(rates.data.dailyBonuses));
  }, [rates.data]);

  function editStage(index: number, patch: Partial<StageFields>) {
    setSaved(false);
    setStages((current) =>
      current.map((stage, at) => (at === index ? { ...stage, ...patch } : stage)),
    );
  }

  async function onSave() {
    const body = parseWorkRates({ perOrder, perKm, stages });
    if (!body) {
      setSaved(false);
      setError(ratesInvalid);
      return;
    }
    setError(null);
    try {
      await save(body).unwrap();
      setSaved(true);
    } catch (caught) {
      setSaved(false);
      setError(problemMessage(caught, "Rates could not be saved"));
    }
  }

  return (
    <Box className="mb-4 rounded-md border border-line bg-paper p-4">
      <Heading level={3}>Partner pay rates</Heading>
      <Text className="mt-1 text-[13px] text-muted">
        Per-order and per-km amounts appear on the delivery partner card. Leave one blank and the
        rider app shows a dash. Daily bonus stages pay from orders delivered that day. Each stage
        pays its own amount once the rider reaches that count, and a rider who reaches every stage
        earns the sum.
      </Text>
      {rates.status === "failed" ? (
        <Text className="mt-3 text-[13px] text-rose">Rates could not be loaded</Text>
      ) : (
        <>
          <Box className="mt-3 grid gap-3 sm:grid-cols-2">
            <label className="grid gap-1">
              <Text className="text-[12px] font-bold text-ink-2">Per order (₹)</Text>
              <Input
                inputMode="numeric"
                aria-label="Per order rupees"
                value={perOrder}
                placeholder="Not set"
                onChange={(event) => {
                  setSaved(false);
                  setPerOrder(event.target.value);
                }}
              />
              <Text className="text-[12px] text-muted">Shown as from ₹…</Text>
            </label>
            <label className="grid gap-1">
              <Text className="text-[12px] font-bold text-ink-2">Per km after 2 km (₹)</Text>
              <Input
                inputMode="numeric"
                aria-label="Per kilometre rupees"
                value={perKm}
                placeholder="Not set"
                onChange={(event) => {
                  setSaved(false);
                  setPerKm(event.target.value);
                }}
              />
              <Text className="text-[12px] text-muted">Shown as + ₹…/km</Text>
            </label>
          </Box>
          <Box className="mt-4 grid gap-2">
            <Text className="text-[12px] font-bold text-ink-2">Daily bonus stages</Text>
            {stages.length === 0 ? (
              <Text className="text-[12px] text-muted">
                No stages. A rider earns no daily bonus.
              </Text>
            ) : (
              stages.map((stage, index) => (
                <Box key={index} className="grid items-end gap-2 sm:grid-cols-[1fr_1fr_auto]">
                  <label className="grid gap-1">
                    <Text className="text-[12px] text-muted">Orders in a day</Text>
                    <Input
                      inputMode="numeric"
                      aria-label={`Orders for stage ${index + 1}`}
                      value={stage.orders}
                      onChange={(event) => editStage(index, { orders: event.target.value })}
                    />
                  </label>
                  <label className="grid gap-1">
                    <Text className="text-[12px] text-muted">Bonus (₹)</Text>
                    <Input
                      inputMode="numeric"
                      aria-label={`Bonus rupees for stage ${index + 1}`}
                      value={stage.rupees}
                      onChange={(event) => editStage(index, { rupees: event.target.value })}
                    />
                  </label>
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={() => {
                      setSaved(false);
                      setStages((current) => current.filter((_, at) => at !== index));
                    }}
                  >
                    Remove stage {index + 1}
                  </Button>
                </Box>
              ))
            )}
            <Button
              type="button"
              variant="line"
              size="sm"
              className="justify-self-start"
              onClick={() => {
                setSaved(false);
                setStages((current) => [...current, { orders: "", rupees: "" }]);
              }}
            >
              Add stage
            </Button>
          </Box>
        </>
      )}
      {error ? <Text className="mt-3 text-[13px] text-rose">{error}</Text> : null}
      {saved ? <Text className="mt-3 text-[13px] text-mid">Rates saved</Text> : null}
      <Button
        className="mt-3"
        type="button"
        disabled={saveState.status === "loading"}
        onClick={() => void onSave()}
      >
        Save rates
      </Button>
    </Box>
  );
}
