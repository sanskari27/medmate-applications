import { useEffect, useRef } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { DashboardLayout } from "@/components/organisms";
import { LoginPage } from "@/screens/login/LoginPage";
import { PinSetupPage } from "@/screens/pin-setup/PinSetup";
import { AppSectionsPage } from "@/screens/app-sections/AppSectionsPage";
import { CatalogPage } from "@/screens/catalog/CatalogPage";
import { CatalogEditorPage } from "@/screens/catalog-editor/CatalogEditorPage";
import { CouponsPage } from "@/screens/coupons/CouponsPage";
import { LeadsPage } from "@/screens/leads/LeadsPage";
import { LeadDetailPage } from "@/screens/lead-detail/LeadDetailPage";
import { PayoutsPage } from "@/screens/payouts/PayoutsPage";
import { PharmacyDetailPage } from "@/screens/pharmacy-detail/PharmacyDetailPage";
import { PrepListPage } from "@/screens/inventory-prep/PrepListPage";
import { PrepSheetPage } from "@/screens/prep-sheet/PrepSheetPage";
import { OrderPrescriptionsPage } from "@/screens/order-prescriptions/OrderPrescriptionsPage";
import { OrderPrescriptionDetailPage } from "@/screens/order-prescription-detail/OrderPrescriptionDetailPage";
import { OrdersPage } from "@/screens/orders/OrdersPage";
import { OrderDetailPage } from "@/screens/order-detail/OrderDetailPage";
import { PrescriptionsPage } from "@/screens/prescriptions/PrescriptionsPage";
import { PrescriptionDetailPage } from "@/screens/prescription-detail/PrescriptionDetailPage";
import { MedicineRequestsPage } from "@/screens/medicine-requests/MedicineRequestsPage";
import { MedicineRequestDetailPage } from "@/screens/medicine-request-detail/MedicineRequestDetailPage";
import { ReviewsPage } from "@/screens/reviews/ReviewsPage";
import { ReviewDetailPage } from "@/screens/review-detail/ReviewDetailPage";
import { RiderCashPage } from "@/screens/rider-cash/RiderCashPage";
import { RidersPage } from "@/screens/riders/RidersPage";
import { RiderDetailPage } from "@/screens/rider-detail/RiderDetailPage";
import { SupportPage } from "@/screens/support/SupportPage";
import { SupportCasePage } from "@/screens/support-case/SupportCasePage";
import { UsersPage } from "@/screens/users/UsersPage";
import { useAuthActions, useAuthState } from "@/store/slices/auth";
import {
  accountRoleLabel,
  canManageCatalog,
  canManageCoupons,
  canManageUsers,
  canPrepareInventory,
  canReview,
  canReviewPrescriptions,
  canSupport,
  canUseAdminPortal,
  canViewOrders,
} from "@/libs/utils/portalAccount/portalAccount";
import { GuestRoute, PinRoute, ProtectedRoute } from "./ProtectedRoute";
import { navRoutes } from "./routeConfig";

export function AppRouter() {
  const { session } = useAuthState();
  const auth = useAuthActions();
  const signOut = useRef(auth.signOut);
  signOut.current = auth.signOut;
  const blockedToken = session && !canUseAdminPortal(session.account) ? session.refreshToken : null;
  const items = navRoutes(session?.account);
  const review = canReview(session?.account);
  const prescriptions = canReviewPrescriptions(session?.account);
  const orders = canViewOrders(session?.account);
  const support = canSupport(session?.account);
  const catalog = canManageCatalog(session?.account);
  const coupons = canManageCoupons(session?.account);
  const prepare = canPrepareInventory(session?.account);
  const users = canManageUsers(session?.account);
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
          {items
            .filter(
              (route) =>
                route.path !== "/reviews" &&
                route.path !== "/riders" &&
                route.path !== "/rider-cash" &&
                route.path !== "/payouts" &&
                route.path !== "/prescriptions" &&
                route.path !== "/order-prescriptions" &&
                route.path !== "/medicine-requests" &&
                route.path !== "/orders" &&
                route.path !== "/support" &&
                route.path !== "/leads" &&
                route.path !== "/catalog" &&
                route.path !== "/app-sections" &&
                route.path !== "/coupons" &&
                route.path !== "/inventory-prep" &&
                route.path !== "/users",
            )
            .map((route) => (
              <Route key={route.path} path={route.path} element={route.element} />
            ))}
          <Route
            path="/reviews"
            element={review ? <ReviewsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/reviews/:pharmacyId"
            element={review ? <ReviewDetailPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/riders"
            element={review ? <RidersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/riders/:accountId"
            element={review ? <RiderDetailPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/rider-cash"
            element={review ? <RiderCashPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/payouts"
            element={review ? <PayoutsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/prescriptions"
            element={prescriptions ? <PrescriptionsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/prescriptions/:prescriptionId"
            element={
              prescriptions ? <PrescriptionDetailPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/order-prescriptions"
            element={
              prescriptions ? <OrderPrescriptionsPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/order-prescriptions/:orderId"
            element={
              prescriptions ? <OrderPrescriptionDetailPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/medicine-requests"
            element={
              prescriptions ? <MedicineRequestsPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/medicine-requests/:requestId"
            element={
              prescriptions ? <MedicineRequestDetailPage /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/orders"
            element={orders ? <OrdersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/orders/:orderId"
            element={orders ? <OrderDetailPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/support"
            element={support ? <SupportPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/support/cases/:caseId"
            element={support ? <SupportCasePage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/leads"
            element={support ? <LeadsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/leads/:leadId"
            element={support ? <LeadDetailPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/catalog"
            element={catalog ? <CatalogPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/catalog/drugs/new"
            element={
              catalog ? <CatalogEditorPage kind="drug" /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/catalog/fmcg/new"
            element={
              catalog ? <CatalogEditorPage kind="fmcg" /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/catalog/drugs/:productId"
            element={
              catalog ? <CatalogEditorPage kind="drug" /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/catalog/fmcg/:productId"
            element={
              catalog ? <CatalogEditorPage kind="fmcg" /> : <Navigate to="/dashboard" replace />
            }
          />
          <Route
            path="/app-sections"
            element={catalog ? <AppSectionsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/coupons"
            element={coupons ? <CouponsPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/inventory-prep"
            element={prepare ? <PrepListPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/inventory-prep/:listId"
            element={prepare ? <PrepSheetPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route
            path="/users"
            element={users ? <UsersPage /> : <Navigate to="/dashboard" replace />}
          />
          <Route path="/pharmacies/:pharmacyId" element={<PharmacyDetailPage />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
