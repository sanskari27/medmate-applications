import { Button, Stack, Text } from "@medmate/ui";
import { IconCheck } from "@/components/atoms/Icon";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";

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
    <PageActions>
      <Stack direction="row" align="center" wrap className="gap-2">
        {dirty ? (
          <Text as="span" variant="caption">
            Unsaved changes
          </Text>
        ) : null}
        <Button
          type="button"
          variant="ghost"
          disabled={!dirty}
          className="max-[767px]:h-11"
          onClick={onDiscard}
        >
          Discard
        </Button>
        <Button
          type="button"
          disabled={!dirty || Boolean(problem)}
          className="max-[767px]:h-11"
          onClick={onSave}
        >
          <IconCheck size={16} /> Save changes
        </Button>
      </Stack>
    </PageActions>
  );
}
