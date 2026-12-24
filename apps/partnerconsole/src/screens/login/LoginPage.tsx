import { Text } from "@medmate/ui";
import { useAuthState } from "@/store/slices/auth";
import { OnboardingCarousel } from "./components/OnboardingCarousel";

export function LoginPage() {
  const { signOutUnheard } = useAuthState();
  return (
    <OnboardingCarousel
      notice={
        signOutUnheard ? (
          <Text className="mb-6 text-13 font-bold text-rose" role="alert">
            This browser is signed out, but the server could not be told, so your session is still
            open there. Close every other tab of this console. A pharmacy owner can also end the old
            session: log in, choose "Forgot PIN" and set a new PIN. That signs out every other
            device.
          </Text>
        ) : null
      }
    />
  );
}
