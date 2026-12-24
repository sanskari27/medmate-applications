import { useEffect, useRef, useState } from "react";
import { Box, Button, Stack, Text } from "@medmate/ui";
import { LoadingState } from "@/components/molecules/PageStates";
import { useAuthActions } from "@/store/slices/auth";

/** A session from before the server sent rights has none. This page gets the account again. */
export function AccountReload() {
  const { reloadAccount, signOut } = useAuthActions();
  const reload = useRef(reloadAccount);
  const [attempt, setAttempt] = useState(0);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let open = true;
    // Rights close this page. If it is still open after the answer, they did not arrive.
    void reload.current().then(() => {
      if (open) setFailed(true);
    });
    return () => {
      open = false;
    };
  }, [attempt]);

  return (
    <Box className="grid min-h-dvh place-items-center bg-canvas p-6">
      {failed ? (
        <Stack role="alert" className="items-center gap-3 text-center">
          <Text className="text-[13.5px] font-bold text-rose-ink">
            Your account could not be loaded.
          </Text>
          <Stack direction="row" className="gap-2">
            <Button
              type="button"
              onClick={() => {
                setFailed(false);
                setAttempt((count) => count + 1);
              }}
            >
              Try again
            </Button>
            <Button type="button" variant="ghost" onClick={() => void signOut()}>
              Log out
            </Button>
          </Stack>
        </Stack>
      ) : (
        <div className="w-full max-w-[360px]">
          <LoadingState label="Loading your account" />
        </div>
      )}
    </Box>
  );
}
