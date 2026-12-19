import { useState } from "react";
import { Button, Stack, Text } from "@medmate/ui";
import { problemMessage } from "@/libs/utils/problemMessage";
import { usePageExportState } from "@/components/organisms/PageChrome/PageChromeContext";

export function ExportCsvButton() {
  const pageExport = usePageExportState();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!pageExport) return null;
  const runExport = pageExport.run;

  async function run() {
    setBusy(true);
    setError(null);
    try {
      await runExport();
    } catch (caught) {
      setError(problemMessage(caught, "Could not export CSV"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Stack align="end" className="shrink-0 gap-1">
      <Button
        type="button"
        variant="ghost"
        disabled={busy || pageExport.disabled}
        className="max-[767px]:h-11"
        onClick={() => void run()}
      >
        Export CSV
      </Button>
      {error ? (
        <Text className="text-xs font-bold text-rose" role="alert">
          {error}
        </Text>
      ) : null}
    </Stack>
  );
}
