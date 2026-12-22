import { useId, type ChangeEvent } from "react";
import { Box } from "../Box";
import { Input } from "../Input";
import { Text } from "../Text";

export function DateFields({
  from,
  to,
  onFrom,
  onTo,
}: {
  from: string;
  to: string;
  onFrom: (value: string) => void;
  onTo: (value: string) => void;
}) {
  const id = useId();
  return (
    <Box className="flex h-9 items-center gap-1 rounded-lg border border-line-2 bg-paper px-2">
      <Input
        id={`${id}-from`}
        aria-label="From"
        type="date"
        variant="plain"
        value={from}
        onChange={(event: ChangeEvent<HTMLInputElement>) => onFrom(event.target.value)}
        className="h-8 w-[138px] py-0 text-13"
      />
      <Text as="span" className="px-0.5 text-13 text-faint">
        –
      </Text>
      <Input
        id={`${id}-to`}
        aria-label="To"
        type="date"
        variant="plain"
        value={to}
        onChange={(event: ChangeEvent<HTMLInputElement>) => onTo(event.target.value)}
        className="h-8 w-[138px] py-0 text-13"
      />
    </Box>
  );
}
