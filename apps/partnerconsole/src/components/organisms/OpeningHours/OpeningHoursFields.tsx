import { Button, Input, Stack, Text, Toggle } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { WEEKDAYS, type OpeningHour } from "./hours";

export function OpeningHoursFields({
  hours,
  onChange,
  className,
}: {
  hours: OpeningHour[];
  onChange: (hours: OpeningHour[]) => void;
  className?: string;
}) {
  const monday = hours.find((hour) => hour.day === "monday");

  function patch(day: string, next: Partial<OpeningHour>) {
    onChange(hours.map((hour) => (hour.day === day ? { ...hour, ...next } : hour)));
  }

  return (
    <fieldset className={cn("m-0 min-w-0 border-0 p-0", className)}>
      <legend className="p-0 text-base font-bold tracking-tight text-ink">Opening hours</legend>
      <Stack
        direction="row"
        align="center"
        justify="between"
        wrap
        className="gap-x-4 gap-y-2 pt-1 pb-3"
      >
        <Text variant="muted">Customers see these hours on nearby pharmacies.</Text>
        <Button
          type="button"
          variant="line"
          size="sm"
          disabled={!monday?.opensAt || !monday.closesAt}
          onClick={() => onChange(WEEKDAYS.map(([day]) => ({ ...monday!, day })))}
        >
          Copy Monday to all days
        </Button>
      </Stack>
      {WEEKDAYS.map(([day, label]) => {
        const hour = hours.find((item) => item.day === day);
        const open = hour ? !hour.closed : false;
        return (
          <Stack
            key={day}
            direction="row"
            align="center"
            wrap
            className="min-h-[52px] gap-x-4 gap-y-2 border-t border-line py-2"
          >
            <Stack direction="row" align="center" gap={3} className="w-[150px] shrink-0">
              <Toggle
                checked={open}
                aria-label={`${label} open`}
                onChange={(next) => patch(day, { closed: !next, opensAt: "", closesAt: "" })}
              />
              <Text as="span" className="font-bold">
                {label}
              </Text>
            </Stack>
            {hour && open ? (
              <Stack
                direction="row"
                align="center"
                gap={2}
                className="max-w-[360px] min-w-[240px] flex-1"
              >
                <Input
                  type="time"
                  step={60}
                  autoComplete="off"
                  aria-label={`${label} opens`}
                  value={hour.opensAt}
                  onChange={(event) => patch(day, { opensAt: event.target.value.slice(0, 5) })}
                />
                <Text as="span" variant="muted">
                  to
                </Text>
                <Input
                  type="time"
                  step={60}
                  autoComplete="off"
                  aria-label={`${label} closes`}
                  value={hour.closesAt}
                  onChange={(event) => patch(day, { closesAt: event.target.value.slice(0, 5) })}
                />
              </Stack>
            ) : (
              <Text as="span" variant="muted">
                Closed
              </Text>
            )}
          </Stack>
        );
      })}
    </fieldset>
  );
}
