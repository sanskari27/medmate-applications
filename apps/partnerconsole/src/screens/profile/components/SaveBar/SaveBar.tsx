import { Button, Stack, Text } from "@medmate/ui";
import { IconCheck } from "@/components/atoms/Icon";

export function SaveBar({
  problem,
  onProblem,
  onDiscard,
  onSave,
}: {
  problem: string | null;
  onProblem: () => void;
  onDiscard: () => void;
  onSave: () => void;
}) {
  return (
    <Stack
      direction="row"
      align="center"
      wrap
      className="sticky bottom-3 z-20 gap-x-4 gap-y-2 rounded-md border border-line-2 bg-paper px-4 py-3 shadow-pop"
    >
      <Stack className="min-w-0 flex-1 basis-[220px] items-start gap-0.5">
        <Text as="span" className="text-13 font-bold">
          Unsaved changes
        </Text>
        {problem ? (
          <Button
            type="button"
            variant="link"
            onClick={onProblem}
            className="justify-start text-left whitespace-normal text-rose-ink underline"
          >
            {problem}
          </Button>
        ) : null}
      </Stack>
      <Stack direction="row" gap={2} className="max-[767px]:w-full max-[767px]:[&>button]:flex-1">
        <Button type="button" variant="ghost" className="max-[767px]:h-11" onClick={onDiscard}>
          Discard
        </Button>
        <Button
          type="button"
          disabled={Boolean(problem)}
          className="max-[767px]:h-11"
          onClick={onSave}
        >
          <IconCheck size={16} /> Save changes
        </Button>
      </Stack>
    </Stack>
  );
}
