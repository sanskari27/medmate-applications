import { useEffect, useState } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { Text } from "@medmate/ui";
import { DashboardLayout } from "@/components/organisms/shell";
import { pharmacyRoleLabel } from "@/libs/utils/authUtils/accountRole";
import { AccountRestrictedPage } from "@/screens/account-restricted";
import { ApplicationStatusPage } from "@/screens/application-status";
import { BillingPage, canOpenBilling } from "@/screens/billing";
import { HospitalsPage, canOpenHospitals } from "@/screens/hospitals";
import { DistributorsPage, canOpenDistributors } from "@/screens/distributors";
import { EmployeesPage, canOpenEmployees } from "@/screens/employees";
import { ExpensesPage, canOpenExpenses } from "@/screens/expenses";
import { InventoryPage, canOpenInventory } from "@/screens/inventory";
import { InvoiceSettingsPage, canOpenInvoiceSettings } from "@/screens/invoice-settings";
import { LoginPage } from "@/screens/login";
import { OffersPage, canOpenOffers } from "@/screens/offers";
import { OnlineOrderDetailPage } from "@/screens/online-order-detail";
import { OnlineOrdersPage, canOpenOnlineOrders } from "@/screens/online-orders";
import { PatientsPage, canOpenPatients } from "@/screens/patients";
import { PinSetupPage } from "@/screens/pin-setup";
import { ProfilePage } from "@/screens/profile";
import { PurchasesPage, canOpenPurchases } from "@/screens/purchases";
import { RacksPage, canOpenRacks } from "@/screens/racks";
import { ReportPage } from "@/screens/report";
import { PayoutsPage, StatementPage } from "@/screens/payouts";
import { ReportsPage, canOpenReports } from "@/screens/reports";
import { SalesPage, canOpenSales } from "@/screens/sales";
import { SetupPage } from "@/screens/setup";
import { SupportPage } from "@/screens/support";
import { UsersPage } from "@/screens/users";
import { readVerification } from "@/services/application";
import { useAppDispatch } from "@/store/hooks";
import { applicationSubmitted, useAuthActions, useAuthState } from "@/store/slices/auth";
import {
  GuestRoute,
  PinRoute,
  ProtectedRoute,
  RestrictedRoute,
  SetupRoute,
  StatusRoute,
} from "./ProtectedRoute";
import { appRoutes } from "./routeConfig";

export function AppRouter() {
  const { session } = useAuthState();
  const auth = useAuthActions();
  const dispatch = useAppDispatch();
  const pharmacyId = session?.account.pharmacyId ?? null;
  const [ready, setReady] = useState(() => !pharmacyId);
  useEffect(() => {
    if (!pharmacyId) {
      setReady(true);
      return;
    }
    let cancelled = false;
    setReady(false);
    void readVerification()
      .then((live) => {
        if (cancelled) return;
        dispatch(
          applicationSubmitted({
            status: live.status,
            rejection: live.rejection,
            pinSetupRequired: live.pinSetupRequired,
            displayName: null,
          }),
        );
      })
      .catch(() => undefined)
      .finally(() => {
        if (!cancelled) setReady(true);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, pharmacyId]);
  const owner = session?.account.pharmacyRole === "owner";
  const employeesOpen = canOpenEmployees(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const invoiceOpen = canOpenInvoiceSettings(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const distributorsOpen = canOpenDistributors(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const purchasesOpen = canOpenPurchases(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const inventoryOpen = canOpenInventory(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const racksOpen = canOpenRacks(session?.account.pharmacyRole, session?.account.permissions);
  const offersOpen = canOpenOffers(session?.account.pharmacyRole, session?.account.permissions);
  const expensesOpen = canOpenExpenses(session?.account.pharmacyRole, session?.account.permissions);
  const reportsOpen = canOpenReports(session?.account.pharmacyRole, session?.account.permissions);
  const billingOpen = canOpenBilling(session?.account.pharmacyRole, session?.account.permissions);
  const onlineOrdersOpen = canOpenOnlineOrders(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const salesOpen = canOpenSales(session?.account.pharmacyRole, session?.account.permissions);
  const patientsOpen = canOpenPatients(session?.account.pharmacyRole, session?.account.permissions);
  const hospitalsOpen = canOpenHospitals(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const ownerPaths = new Set(["/users", "/support", "/profile"]);
  const managementPaths = new Set([
    "/employees",
    "/invoice-settings",
    "/users",
    "/profile",
    "/support",
  ]);
  const counterPaths = new Set(["/billing", "/online-orders", "/sales", "/patients"]);
  let counterLabeled = false;
  const hospitalPaths = new Set(["/hospitals", "/hospital-billing", "/hospital-sales"]);
  let hospitalLabeled = false;
  const cataloguePaths = new Set([
    "/distributors",
    "/purchases",
    "/inventory",
    "/racks",
    "/offers",
  ]);
  let catalogueLabeled = false;
  const businessPaths = new Set(["/expenses", "/reports"]);
  let businessLabeled = false;
  let managementLabeled = false;
  const items = appRoutes
    .filter((route) => {
      if (route.path === "/employees") return employeesOpen;
      if (route.path === "/invoice-settings") return invoiceOpen;
      if (route.path === "/distributors") return distributorsOpen;
      if (route.path === "/purchases") return purchasesOpen;
      if (route.path === "/inventory") return inventoryOpen;
      if (route.path === "/racks") return racksOpen;
      if (route.path === "/offers") return offersOpen;
      if (route.path === "/expenses") return expensesOpen;
      if (route.path === "/reports") return reportsOpen;
      if (route.path === "/billing") return billingOpen;
      if (route.path === "/online-orders") return onlineOrdersOpen;
      if (route.path === "/sales") return salesOpen;
      if (route.path === "/patients") return patientsOpen;
      if (route.path === "/hospitals") return hospitalsOpen;
      if (route.path === "/hospital-billing") return billingOpen;
      if (route.path === "/hospital-sales") return salesOpen;
      return !ownerPaths.has(route.path) || owner;
    })
    .map((route) => {
      let next = route;
      if (counterPaths.has(route.path)) {
        next = counterLabeled ? { ...route, group: undefined } : { ...route, group: "Counter" };
        counterLabeled = true;
      }
      if (hospitalPaths.has(route.path)) {
        next = hospitalLabeled ? { ...route, group: undefined } : { ...route, group: "Hospital" };
        hospitalLabeled = true;
      }
      if (cataloguePaths.has(route.path)) {
        next = catalogueLabeled ? { ...route, group: undefined } : { ...route, group: "Catalogue" };
        catalogueLabeled = true;
      }
      if (businessPaths.has(route.path)) {
        next = businessLabeled ? { ...route, group: undefined } : { ...route, group: "Business" };
        businessLabeled = true;
      }
      if (!managementPaths.has(route.path)) return next;
      if (managementLabeled) return { ...next, group: undefined };
      managementLabeled = true;
      return { ...next, group: "Management" };
    });
  if (!ready) return <Text className="text-sm text-muted">Loading your pharmacy</Text>;
  return (
    <Routes>
      <Route element={<GuestRoute />}>
        <Route path="/" element={<LoginPage />} />
        <Route path="/login" element={<LoginPage />} />
      </Route>
      <Route element={<PinRoute />}>
        <Route path="/pin" element={<PinSetupPage />} />
      </Route>
      <Route element={<SetupRoute />}>
        <Route path="/setup" element={<SetupPage />} />
      </Route>
      <Route element={<StatusRoute />}>
        <Route path="/application-status" element={<ApplicationStatusPage />} />
      </Route>
      <Route element={<RestrictedRoute />}>
        <Route path="/account-restricted" element={<AccountRestrictedPage />} />
      </Route>
      <Route element={<ProtectedRoute />}>
        <Route
          element={
            <DashboardLayout
              items={items}
              displayName={session?.account.displayName || "Pharmacist"}
              roleLabel={pharmacyRoleLabel(session?.account.pharmacyRole)}
              onSignOut={() => void auth.signOut()}
            />
          }
        >
          {items
            .filter(
              (route) =>
                !ownerPaths.has(route.path) &&
                route.path !== "/employees" &&
                route.path !== "/invoice-settings" &&
                route.path !== "/distributors" &&
                route.path !== "/purchases" &&
                route.path !== "/inventory" &&
                route.path !== "/racks" &&
                route.path !== "/offers" &&
                route.path !== "/expenses" &&
                route.path !== "/reports" &&
                route.path !== "/billing" &&
                route.path !== "/online-orders" &&
                route.path !== "/sales" &&
                route.path !== "/patients" &&
                route.path !== "/hospitals" &&
                route.path !== "/hospital-billing" &&
                route.path !== "/hospital-sales",
            )
            .map((route) => (
              <Route key={route.path} path={route.path} element={route.element} />
            ))}
          <Route
            path="/distributors"
            element={distributorsOpen ? <DistributorsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/purchases"
            element={purchasesOpen ? <PurchasesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/purchases/:id"
            element={purchasesOpen ? <PurchasesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/inventory"
            element={inventoryOpen ? <InventoryPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/racks"
            element={racksOpen ? <RacksPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/billing"
            element={billingOpen ? <BillingPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/online-orders"
            element={onlineOrdersOpen ? <OnlineOrdersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/online-orders/:orderId"
            element={
              onlineOrdersOpen ? <OnlineOrderDetailPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/sales"
            element={salesOpen ? <SalesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/sales/:id"
            element={salesOpen ? <SalesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/patients"
            element={patientsOpen ? <PatientsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/hospitals"
            element={hospitalsOpen ? <HospitalsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/hospital-billing"
            element={
              billingOpen ? <BillingPage mode="hospital" /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/hospital-sales"
            element={
              salesOpen ? (
                <SalesPage lockedChannel="hospital" />
              ) : (
                <Navigate to="/dashboard" replace />
              )
            }
          />
          <Route
            path="/hospital-sales/:id"
            element={
              salesOpen ? (
                <SalesPage lockedChannel="hospital" />
              ) : (
                <Navigate to="/dashboard" replace />
              )
            }
          />
          <Route
            path="/offers"
            element={offersOpen ? <OffersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/expenses"
            element={expensesOpen ? <ExpensesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/reports"
            element={reportsOpen ? <ReportsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/reports/payouts"
            element={reportsOpen ? <PayoutsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/reports/payouts/statement"
            element={reportsOpen ? <StatementPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/reports/:reportId"
            element={reportsOpen ? <ReportPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/employees"
            element={employeesOpen ? <EmployeesPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/invoice-settings"
            element={invoiceOpen ? <InvoiceSettingsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/users"
            element={owner ? <UsersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/support"
            element={owner ? <SupportPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/support/:caseId"
            element={owner ? <SupportPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/profile"
            element={owner ? <ProfilePage /> : <Navigate to="/dashboard" replace />}
          />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
