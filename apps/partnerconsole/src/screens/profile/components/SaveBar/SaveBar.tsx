import { Box, Button, Stack, Text } from "@medmate/ui";
import { IconCheck } from "@/components/atoms/Icon";

export function SaveBar({
  dirty,
  problem,
  onDiscard,
  onSave,
}: {
  dirty: boolean;
  problem?: string | null;
  onDiscard: () => void;
  onSave: () => void;
}) {
  return (
    <Box className="sticky bottom-0 z-20 border-t border-line bg-paper/95 pt-4 backdrop-blur">
      <Stack direction="row" align="center" justify="center" wrap className="gap-2.5">
        {problem ? (
          <Text as="span" className="text-[12.5px] font-bold text-rose" role="alert">
            {problem}
          </Text>
        ) : dirty ? (
          <Text as="span" variant="caption">
            Unsaved changes
          </Text>
        ) : null}
        <Button type="button" variant="ghost" disabled={!dirty} onClick={onDiscard}>
          Discard
        </Button>
        <Button type="button" disabled={!dirty || Boolean(problem)} onClick={onSave}>
          <IconCheck size={16} /> Save changes
        </Button>
      </Stack>
    </Box>
  );
}
