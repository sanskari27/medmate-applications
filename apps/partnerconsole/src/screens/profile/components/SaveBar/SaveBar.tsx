import { Box, Button, Stack, Text } from "@medmate/ui";
import { IconCheck } from "@/components/atoms/Icon";

export function SaveBar({
  dirty,
  onDiscard,
  onSave,
}: {
  dirty: boolean;
  onDiscard: () => void;
  onSave: () => void;
}) {
  return (
    <Box className="sticky bottom-0 z-20 border-t border-line bg-paper/95 pt-4 backdrop-blur">
      <Stack direction="row" align="center" justify="center" wrap className="gap-2.5">
        {dirty ? (
          <Text as="span" variant="caption">
            Unsaved changes
          </Text>
        ) : null}
        <Button type="button" variant="ghost" disabled={!dirty} onClick={onDiscard}>
          Discard
        </Button>
        <Button type="button" disabled={!dirty} onClick={onSave}>
          <IconCheck size={16} /> Save changes
        </Button>
      </Stack>
    </Box>
  );
}
