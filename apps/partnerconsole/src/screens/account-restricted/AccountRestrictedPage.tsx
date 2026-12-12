import { SetupShell } from "@/components/organisms/SetupShell/SetupShell";
import { useAuthActions } from "@/store/slices/auth";
import { AccountRestricted } from "./components/AccountRestricted";

export function AccountRestrictedPage() {
  const auth = useAuthActions();
  return (
    <SetupShell onSignOut={() => void auth.signOut()}>
      <AccountRestricted />
    </SetupShell>
  );
}
