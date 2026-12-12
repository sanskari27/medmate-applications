import { SetupShell } from "@/components/organisms/SetupShell/SetupShell";
import { useAuthActions, useAuthState } from "@/store/slices/auth";
import { ApplicationStatus } from "./components/ApplicationStatus";

export function ApplicationStatusPage() {
  const { session } = useAuthState();
  const auth = useAuthActions();
  return (
    <SetupShell onSignOut={() => void auth.signOut()}>
      <ApplicationStatus status={session?.account.verificationStatus ?? "pending_compliance"} />
    </SetupShell>
  );
}
