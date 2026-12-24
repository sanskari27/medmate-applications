import { useEffect, useRef } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { DashboardLayout } from "@/components/organisms";
import { LoginPage } from "@/screens/login/LoginPage";
import { PinSetupPage } from "@/screens/pin-setup/PinSetup";
import { NoRightPage } from "@/screens/no-right/NoRightPage";
import { useAuthActions, useAuthState } from "@/store/slices/auth";
import { accountRoleLabel, can, canUseAdminPortal } from "@/libs/utils/portalAccount/portalAccount";
import { GuestRoute, PinRoute, ProtectedRoute } from "./ProtectedRoute";
import { appRoutes, detailRoutes, navRoutes } from "./routeConfig";

export function AppRouter() {
  const { session } = useAuthState();
  const auth = useAuthActions();
  const signOut = useRef(auth.signOut);
  signOut.current = auth.signOut;
  const blockedToken = session && !canUseAdminPortal(session.account) ? session.refreshToken : null;
  const items = navRoutes(session?.account);
  const roleLabel = session ? accountRoleLabel(session.account) : "";
  const storedName = session?.account.displayName?.trim() ?? "";
  const displayName = storedName || roleLabel;
  useEffect(() => {
    if (!blockedToken) return;
    void signOut.current();
  }, [blockedToken]);
  return (
    <Routes>
      <Route element={<GuestRoute />}>
        <Route path="/" element={<LoginPage />} />
      </Route>
      <Route element={<PinRoute />}>
        <Route path="/pin" element={<PinSetupPage />} />
      </Route>
      <Route element={<ProtectedRoute />}>
        <Route
          element={
            <DashboardLayout
              items={items}
              displayName={displayName}
              roleLabel={storedName ? roleLabel : ""}
              onSignOut={() => void auth.signOut()}
            />
          }
        >
          {[...appRoutes, ...detailRoutes].map(({ path, right, element }) =>
            element ? (
              <Route
                key={path}
                path={path}
                element={
                  !right || can(session?.account, right) ? element : <NoRightPage right={right} />
                }
              />
            ) : null,
          )}
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
