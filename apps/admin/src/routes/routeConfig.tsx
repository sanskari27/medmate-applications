import type { ReactNode } from "react";
import type { NavEntry } from "@/components/organisms";
import type { Account, Right } from "@/libs/types";
import { can } from "@/libs/utils/portalAccount/portalAccount";
import { AccountPage } from "@/screens/account/AccountPage";
import { ChannelsPage } from "@/screens/channels/ChannelsPage";
import { MessagesPage } from "@/screens/messages/MessagesPage";
import { AppSectionsPage } from "@/screens/app-sections/AppSectionsPage";
import { AuditLogPage } from "@/screens/audit-log/AuditLogPage";
import { AuditRowPage } from "@/screens/audit-row/AuditRowPage";
import { CashoutsPage } from "@/screens/cash-outs/CashoutsPage";
import { CashoutDetailPage } from "@/screens/cashout-detail/CashoutDetailPage";
import { CatalogPage } from "@/screens/catalog/CatalogPage";
import { CouponsPage } from "@/screens/coupons/CouponsPage";
import { PrepListPage } from "@/screens/inventory-prep/PrepListPage";
import { DashboardPage } from "@/screens/dashboard/DashboardPage";
import { FaqsPage } from "@/screens/faqs/FaqsPage";
import { LeadsPage } from "@/screens/leads/LeadsPage";
import { OrderPayoutPage } from "@/screens/order-payout/OrderPayoutPage";
import { PaymentDetailPage } from "@/screens/payment-detail/PaymentDetailPage";
import { PaymentsPage } from "@/screens/payments/PaymentsPage";
import { PayoutsPage } from "@/screens/payouts/PayoutsPage";
import { PharmaciesPage } from "@/screens/pharmacies/PharmaciesPage";
import { OrderPrescriptionsPage } from "@/screens/order-prescriptions/OrderPrescriptionsPage";
import { OrdersPage } from "@/screens/orders/OrdersPage";
import { PrescriptionsPage } from "@/screens/prescriptions/PrescriptionsPage";
import { MedicineRequestsPage } from "@/screens/medicine-requests/MedicineRequestsPage";
import { RequestDetailPage } from "@/screens/request-detail/RequestDetailPage";
import { RequestsPage } from "@/screens/requests/RequestsPage";
import { ReviewsPage } from "@/screens/reviews/ReviewsPage";
import { RiderAccountPage } from "@/screens/rider-account/RiderAccountPage";
import { RiderCashPage } from "@/screens/rider-cash/RiderCashPage";
import { RidersPage } from "@/screens/riders/RidersPage";
import { SupportPage } from "@/screens/support/SupportPage";
import { CatalogEditorPage } from "@/screens/catalog-editor/CatalogEditorPage";
import { LeadDetailPage } from "@/screens/lead-detail/LeadDetailPage";
import { MedicineRequestDetailPage } from "@/screens/medicine-request-detail/MedicineRequestDetailPage";
import { OrderDetailPage } from "@/screens/order-detail/OrderDetailPage";
import { OrderPrescriptionDetailPage } from "@/screens/order-prescription-detail/OrderPrescriptionDetailPage";
import { PharmacyDetailPage } from "@/screens/pharmacy-detail/PharmacyDetailPage";
import { PrepSheetPage } from "@/screens/prep-sheet/PrepSheetPage";
import { PrescriptionDetailPage } from "@/screens/prescription-detail/PrescriptionDetailPage";
import { ReviewDetailPage } from "@/screens/review-detail/ReviewDetailPage";
import { RiderDetailPage } from "@/screens/rider-detail/RiderDetailPage";
import { RoleGuidePage } from "@/screens/role-guide/RoleGuidePage";
import { ShopPayoutsPage } from "@/screens/shop-payouts/ShopPayoutsPage";
import { SensitiveViewsPage } from "@/screens/sensitive-views/SensitiveViewsPage";
import { SupportCasePage } from "@/screens/support-case/SupportCasePage";
import { TeamChatPage } from "@/screens/team-chat/TeamChatPage";
import { UserDetailPage } from "@/screens/user-detail/UserDetailPage";
import { UsersPage } from "@/screens/users/UsersPage";

/**
 * A page without a right is open to every member of staff.
 * An entry without an element is a filtered view of the page above it.
 */
export type AppRoute = NavEntry & { element?: ReactNode; right?: Right };

/** The menu, in its order. A filtered view of a page is a second entry for the same page. */
export const appRoutes: AppRoute[] = [
  { path: "/dashboard", label: "Home", group: "Today", element: <DashboardPage /> },
  {
    path: "/team-chat",
    label: "Team Chat",
    group: "Today",
    right: "team-chat:use",
    element: <TeamChatPage />,
  },
  {
    path: "/approvals",
    right: "approvals:act",
    label: "Approvals",
    group: "Today",
    queue: "approvals",
    element: <RequestsPage />,
  },
  {
    path: "/my-requests",
    right: "approvals:prepare",
    label: "My requests",
    group: "Today",
    element: <RequestsPage mine />,
  },
  {
    path: "/orders",
    right: "orders:read",
    label: "All orders",
    group: "Orders",
    element: <OrdersPage />,
  },
  {
    path: "/orders?status=STUCK&sort=oldest",
    right: "orders:read",
    label: "Stuck orders",
    group: "Orders",
    queue: "stuckOrders",
  },
  {
    path: "/pharmacies",
    right: "pharmacies:read",
    label: "Directory",
    group: "Pharmacies",
    element: <PharmaciesPage />,
  },
  {
    path: "/reviews",
    right: "applications:act",
    label: "Applications",
    group: "Pharmacies",
    queue: "applications",
    element: <ReviewsPage />,
  },
  {
    path: "/riders",
    right: "rider-bank:read",
    label: "Directory",
    group: "Riders",
    element: <RidersPage />,
  },
  {
    path: "/riders?status=pending",
    right: "riders:act",
    label: "Applications",
    group: "Riders",
    queue: "riderApplications",
  },
  {
    path: "/riders?status=bank_hold",
    right: "rider-bank:act",
    label: "Bank changes",
    group: "Riders",
    queue: "bankChanges",
  },
  {
    path: "/prescriptions",
    right: "prescriptions:act",
    label: "Uploads",
    group: "Clinical",
    queue: "prescriptions",
    element: <PrescriptionsPage />,
  },
  {
    path: "/order-prescriptions",
    right: "prescriptions:act",
    label: "Order prescriptions",
    group: "Clinical",
    queue: "orderPrescriptions",
    element: <OrderPrescriptionsPage />,
  },
  {
    path: "/medicine-requests",
    right: "prescriptions:act",
    label: "Medicine requests",
    group: "Clinical",
    queue: "medicineRequests",
    element: <MedicineRequestsPage />,
  },
  {
    path: "/payouts",
    right: "payouts:read",
    label: "Payouts",
    group: "Money",
    element: <PayoutsPage />,
  },
  {
    path: "/payouts/payments",
    right: "payouts:read",
    label: "Pharmacy payments",
    group: "Money",
    element: <PaymentsPage />,
  },
  {
    path: "/rider-cash",
    right: "payouts:read",
    label: "Rider cash",
    group: "Money",
    element: <RiderCashPage />,
  },
  {
    path: "/cash-outs",
    right: "payouts:read",
    label: "Cash-outs",
    group: "Money",
    queue: "cashouts",
    element: <CashoutsPage />,
  },
  {
    path: "/support",
    right: "support:read",
    label: "Cases",
    group: "Growth and support",
    queue: "cases",
    element: <SupportPage />,
  },
  {
    path: "/support/faqs",
    right: "support:read",
    label: "FAQs",
    group: "Growth and support",
    element: <FaqsPage />,
  },
  {
    path: "/leads",
    right: "leads:act",
    label: "Leads",
    group: "Growth and support",
    queue: "leads",
    element: <LeadsPage />,
  },
  {
    path: "/coupons",
    right: "coupons:read",
    label: "Coupons",
    group: "Growth and support",
    element: <CouponsPage />,
  },
  {
    path: "/catalog",
    right: "catalog:read",
    label: "Catalogue",
    group: "Platform",
    element: <CatalogPage />,
  },
  {
    path: "/app-sections",
    right: "catalog:read",
    label: "App sections",
    group: "Platform",
    element: <AppSectionsPage />,
  },
  {
    path: "/inventory-prep",
    right: "catalog:act",
    label: "Opening stock",
    group: "Platform",
    element: <PrepListPage />,
  },
  {
    path: "/users",
    right: "staff:read",
    label: "Staff",
    group: "Platform",
    element: <UsersPage />,
  },
  {
    path: "/audit",
    right: "audit:read",
    label: "Audit log",
    group: "Platform",
    element: <AuditLogPage />,
  },
  {
    path: "/sensitive-views",
    right: "audit:read",
    label: "Sensitive views",
    group: "Platform",
    element: <SensitiveViewsPage />,
  },
  {
    path: "/messages",
    right: "messages:read",
    label: "Send log",
    group: "Platform",
    element: <MessagesPage />,
  },
  {
    path: "/channels",
    right: "messages:read",
    label: "Channel health",
    group: "Platform",
    element: <ChannelsPage />,
  },
  { path: "/role-guide", label: "Role guide", group: "Platform", element: <RoleGuidePage /> },
];

/** Pages that open from a list and have no menu item. */
export const detailRoutes: { path: string; right?: Right; element: ReactNode }[] = [
  { path: "/pharmacies/:pharmacyId", right: "pharmacies:read", element: <PharmacyDetailPage /> },
  { path: "/payouts/payments/:paymentId", right: "payouts:read", element: <PaymentDetailPage /> },
  { path: "/payouts/shops/:pharmacyId", right: "payouts:read", element: <ShopPayoutsPage /> },
  {
    path: "/payouts/shops/:pharmacyId/orders/:payoutId",
    right: "payouts:read",
    element: <OrderPayoutPage />,
  },
  { path: "/rider-cash/:accountId", right: "payouts:read", element: <RiderAccountPage /> },
  { path: "/cash-outs/:cashoutId", right: "payouts:read", element: <CashoutDetailPage /> },
  { path: "/reviews/:pharmacyId", right: "applications:act", element: <ReviewDetailPage /> },
  { path: "/riders/:accountId", right: "rider-bank:read", element: <RiderDetailPage /> },
  {
    path: "/prescriptions/:prescriptionId",
    right: "prescriptions:act",
    element: <PrescriptionDetailPage />,
  },
  {
    path: "/order-prescriptions/:orderId",
    right: "prescriptions:act",
    element: <OrderPrescriptionDetailPage />,
  },
  {
    path: "/medicine-requests/:requestId",
    right: "prescriptions:act",
    element: <MedicineRequestDetailPage />,
  },
  { path: "/orders/:orderId", right: "orders:read", element: <OrderDetailPage /> },
  { path: "/support/cases/:caseId", right: "support:read", element: <SupportCasePage /> },
  { path: "/leads/:leadId", right: "leads:act", element: <LeadDetailPage /> },
  { path: "/catalog/drugs/new", right: "catalog:act", element: <CatalogEditorPage kind="drug" /> },
  { path: "/catalog/fmcg/new", right: "catalog:act", element: <CatalogEditorPage kind="fmcg" /> },
  {
    path: "/catalog/drugs/:productId",
    right: "catalog:act",
    element: <CatalogEditorPage kind="drug" />,
  },
  {
    path: "/catalog/fmcg/:productId",
    right: "catalog:act",
    element: <CatalogEditorPage kind="fmcg" />,
  },
  { path: "/inventory-prep/:listId", right: "catalog:act", element: <PrepSheetPage /> },
  { path: "/users/:staffId", right: "staff:read", element: <UserDetailPage /> },
  { path: "/approvals/:requestId", right: "approvals:prepare", element: <RequestDetailPage /> },
  { path: "/audit/:auditId", right: "audit:read", element: <AuditRowPage /> },
  // Opened from the name in the menu. Open to every member of staff.
  { path: "/account", element: <AccountPage /> },
];

export function navRoutes(account: Account | null | undefined): AppRoute[] {
  return appRoutes.filter((route) => !route.right || can(account, route.right));
}
