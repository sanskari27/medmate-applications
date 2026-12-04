import { useEffect, useState } from "react";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Heading } from "@/components/ui/Heading";
import { Input } from "@/components/ui/Input";
import { Text } from "@/components/ui/Text";
import { problemMessage } from "../../problemMessage";
import { useRiderWorkRatesQuery, useSaveRiderWorkRatesMutation } from "../../riders.api";
import { amountField, parseWorkRates, ratesInvalid } from "../../workRatesForm";

export function RiderWorkRatesCard() {
  const rates = useRiderWorkRatesQuery();
  const [save, saveState] = useSaveRiderWorkRatesMutation();
  const [perOrder, setPerOrder] = useState("");
  const [perKm, setPerKm] = useState("");
  const [dailyBonus, setDailyBonus] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    if (!rates.data) return;
    setPerOrder(amountField(rates.data.perOrderRupees));
    setPerKm(amountField(rates.data.perKmRupees));
    setDailyBonus(amountField(rates.data.dailyBonusRupees));
  }, [rates.data]);

  async function onSave() {
    const body = parseWorkRates({ perOrder, perKm, dailyBonus });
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
        These rupee amounts appear on the delivery partner card. Leave a field blank and the rider
        app shows a dash. The two work options themselves stay fixed.
      </Text>
      {rates.isError ? (
        <Text className="mt-3 text-[13px] text-rose">Rates could not be loaded</Text>
      ) : (
        <Box className="mt-3 grid gap-3 sm:grid-cols-3">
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
          <label className="grid gap-1">
            <Text className="text-[12px] font-bold text-ink-2">Daily bonus (₹)</Text>
            <Input
              inputMode="numeric"
              aria-label="Daily bonus rupees"
              value={dailyBonus}
              placeholder="Not set"
              onChange={(event) => {
                setSaved(false);
                setDailyBonus(event.target.value);
              }}
            />
            <Text className="text-[12px] text-muted">Shown as up to ₹…</Text>
          </label>
        </Box>
      )}
      {error ? <Text className="mt-3 text-[13px] text-rose">{error}</Text> : null}
      {saved ? <Text className="mt-3 text-[13px] text-mid">Rates saved</Text> : null}
      <Button
        className="mt-3"
        type="button"
        disabled={saveState.isLoading}
        onClick={() => void onSave()}
      >
        Save rates
      </Button>
    </Box>
  );
}
