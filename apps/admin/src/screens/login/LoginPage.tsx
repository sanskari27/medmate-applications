import { Notice } from "@/components/molecules/Notice";
import { useAuthState } from "@/store/slices/auth";
import { OnboardingCarousel } from "./components/OnboardingCarousel";

export function LoginPage() {
  const { signOutUnheard } = useAuthState();
  return (
    <OnboardingCarousel
      notice={
        signOutUnheard ? (
          <Notice tone="bad">
            This browser is signed out, but the server could not be told, so your session is still
            open there. Close every other tab of this portal. If somebody else can use this
            computer, end the session: an admin opens you under Staff and presses "End all
            sessions".
          </Notice>
        ) : null
      }
    />
  );
}
