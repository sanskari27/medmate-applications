import { useEffect } from "react";
import { Text } from "@medmate/ui";
import { SetupShell } from "@/components/organisms/SetupShell/SetupShell";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { loadApplication, submitApplication } from "@/store/slices/application";
import { selectApplication } from "@/store/slices/application";
import { applicationSubmitted, useAuthActions, useAuthState } from "@/store/slices/auth";
import { SetupWizard } from "./components/SetupWizard";

export function SetupPage() {
  const { session } = useAuthState();
  const auth = useAuthActions();
  const dispatch = useAppDispatch();
  const application = useAppSelector(selectApplication);

  useEffect(() => {
    void dispatch(loadApplication());
  }, [dispatch]);

  async function onSubmit(body: FormData) {
    try {
      const saved = await dispatch(submitApplication(body)).unwrap();
      const name = body.get("name");
      dispatch(
        applicationSubmitted({
          status: saved.status,
          rejection: saved.rejection,
          pinSetupRequired: saved.pinSetupRequired,
          displayName: typeof name === "string" ? name : null,
        }),
      );
      return null;
    } catch (error) {
      return problemMessage(error, "Could not submit the application");
    }
  }

  function signOut() {
    void auth.signOut();
  }

  if (!session) return null;
  if (application.status === "loading") {
    return (
      <SetupShell onSignOut={signOut}>
        <Text>Loading your application</Text>
      </SetupShell>
    );
  }
  if (application.status === "failed" || !application.data) {
    return (
      <SetupShell onSignOut={signOut}>
        <Text>Could not load the application</Text>
      </SetupShell>
    );
  }
  return (
    <SetupWizard
      phone={session.account.phone}
      application={application.data}
      onSubmit={onSubmit}
      onSignOut={signOut}
    />
  );
}
