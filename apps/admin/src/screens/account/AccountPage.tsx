import { Loaded } from "@/components/molecules/PageStates";
import { FactList, Section } from "@/components/molecules/Section";
import { Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useLoad } from "@/libs/hooks/useLoad";
import { accountRoleLabel } from "@/libs/utils/portalAccount/portalAccount";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchAlertEmail, selectAlertEmail } from "@/store/slices/account";
import { useAuthState } from "@/store/slices/auth";
import { AlertEmailForms } from "./components/AlertEmailForms";
import { RecoveryCodes } from "./components/RecoveryCodes";

export function AccountPage() {
  const dispatch = useAppDispatch();
  const account = useAuthState().session?.account;
  const email = useAppSelector(selectAlertEmail);
  const action = useAction();
  const reload = useLoad(() => dispatch(fetchAlertEmail()));

  return (
    <Page title="Your account" notice={action.notice}>
      <Section title="Your details">
        <FactList
          columns={3}
          items={[
            ["Name", account?.displayName],
            ["Phone", account?.phone],
            ["Roles", account ? accountRoleLabel(account) : null],
          ]}
        />
      </Section>
      <Section title="Email address for alerts">
        <Loaded
          state={email}
          loading="Loading your email address"
          failed="Could not load your email address"
          onRetry={reload}
        >
          {(data) => <AlertEmailForms data={data} action={action} />}
        </Loaded>
      </Section>
      {account?.accountType === "admin" ? <RecoveryCodes /> : null}
    </Page>
  );
}
