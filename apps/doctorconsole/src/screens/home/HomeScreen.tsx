import { Box, Button, Stack, Text } from "@medmate/ui";
import { Card } from "@/components/atoms/Card";
import { Brand } from "@/components/molecules/Brand";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  clearErrors,
  selectPinConfigured,
  selectSession,
  signOut as signOutThunk,
} from "@/store/slices/auth";

export function HomeScreen({
  onSetPin,
  onSignedOut,
}: {
  onSetPin: () => void;
  onSignedOut: () => void;
}) {
  const dispatch = useAppDispatch();
  const session = useAppSelector(selectSession);
  const pinConfigured = useAppSelector(selectPinConfigured);
  if (!session) return null;

  async function signOut() {
    await dispatch(signOutThunk());
    dispatch(clearErrors());
    onSignedOut();
  }

  return (
    <Stack className="min-h-dvh bg-canvas">
      <Stack
        direction="row"
        align="center"
        justify="between"
        className="border-b border-line bg-paper px-6 py-3"
      >
        <Brand compact />
        <Button variant="ghost" onClick={() => void signOut()}>
          Sign out
        </Button>
      </Stack>
      <Stack className="mx-auto w-full max-w-3xl gap-4 px-6 py-8">
        <Stack direction="row" className="gap-3 max-[767px]:flex-col">
          <Card title="The chair" body="Consultations open on this desk." />
          <Card
            title="The rooms"
            body="Reception, nursing, lab, and accounts share this sign-in."
          />
        </Stack>
        {pinConfigured ? null : (
          <Box className="rounded-lg border border-line bg-wash-2 p-4">
            <Text className="text-[13.5px] text-ink-2">
              No PIN yet. Add one for a faster return, or leave the text code as it is.
            </Text>
            <Button
              variant="secondary"
              className="mt-3"
              onClick={() => {
                dispatch(clearErrors());
                onSetPin();
              }}
            >
              Set a PIN
            </Button>
          </Box>
        )}
      </Stack>
    </Stack>
  );
}
