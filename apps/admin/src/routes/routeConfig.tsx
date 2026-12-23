import type { ReactNode } from "react";
import type { NavEntry } from "@/components/organisms";
import {
  IconCheck,
  IconDashboard,
  IconGlobe,
  IconHelp,
  IconReceipt,
  IconRx,
  IconStore,
  IconTag,
  IconUsers,
} from "@/components/atoms/Icon";
import type { Account } from "@/libs/types";
import {
  canManageCatalog,
  canManageCoupons,
  canManageUsers,
  canPrepareInventory,
  canReview,
  canReviewPrescriptions,
  canSupport,
  canViewOrders,
} from "@/libs/utils/portalAccount/portalAccount";
import { AppSectionsPage } from "@/screens/app-sections/AppSectionsPage";
import { CatalogPage } from "@/screens/catalog/CatalogPage";
import { CouponsPage } from "@/screens/coupons/CouponsPage";
import { PrepListPage } from "@/screens/inventory-prep/PrepListPage";
import { DashboardPage } from "@/screens/dashboard/DashboardPage";
import { LeadsPage } from "@/screens/leads/LeadsPage";
import { PayoutsPage } from "@/screens/payouts/PayoutsPage";
import { PharmaciesPage } from "@/screens/pharmacies/PharmaciesPage";
import { OrderPrescriptionsPage } from "@/screens/order-prescriptions/OrderPrescriptionsPage";
import { OrdersPage } from "@/screens/orders/OrdersPage";
import { PrescriptionsPage } from "@/screens/prescriptions/PrescriptionsPage";
import { MedicineRequestsPage } from "@/screens/medicine-requests/MedicineRequestsPage";
import { ReviewsPage } from "@/screens/reviews/ReviewsPage";
import { RiderCashPage } from "@/screens/rider-cash/RiderCashPage";
import { RidersPage } from "@/screens/riders/RidersPage";
import { SupportPage } from "@/screens/support/SupportPage";
import { UsersPage } from "@/screens/users/UsersPage";

export type AppRoute = NavEntry & { element: ReactNode };

export const appRoutes: AppRoute[] = [
  {
    path: "/dashboard",
    label: "Home",
    title: "Home",
    sub: "Platform",
    icon: <IconDashboard size={19} />,
    element: <DashboardPage />,
  },
  {
    path: "/pharmacies",
    label: "Pharmacies",
    title: "Pharmacies",
    sub: "Owners",
    group: "Pharmacies",
    icon: <IconStore size={19} />,
    element: <PharmaciesPage />,
  },
  {
    path: "/reviews",
    label: "Reviews",
    title: "Reviews",
    sub: "Applications",
    icon: <IconCheck size={19} />,
    element: <ReviewsPage />,
  },
  {
    path: "/riders",
    label: "Riders",
    title: "Riders",
    sub: "Onboarding",
    group: "Riders",
    icon: <IconUsers size={19} />,
    element: <RidersPage />,
  },
  {
    path: "/rider-cash",
    label: "Rider cash",
    title: "Rider cash",
    sub: "Deposits and cash-outs",
    group: "Riders",
    icon: <IconReceipt size={19} />,
    element: <RiderCashPage />,
  },
  {
    path: "/prescriptions",
    label: "Prescriptions",
    title: "Prescriptions",
    sub: "Pharmacist review",
    group: "Prescriptions",
    icon: <IconRx size={19} />,
    element: <PrescriptionsPage />,
  },
  {
    path: "/order-prescriptions",
    label: "Order Prescriptions",
    title: "Order Prescriptions",
    sub: "Placed order review",
    group: "Prescriptions",
    icon: <IconRx size={19} />,
    element: <OrderPrescriptionsPage />,
  },
  {
    path: "/medicine-requests",
    label: "Medicine requests",
    title: "Medicine requests",
    sub: "Pharmacist review",
    group: "Prescriptions",
    icon: <IconRx size={19} />,
    element: <MedicineRequestsPage />,
  },
  {
    path: "/orders",
    label: "Orders",
    title: "Orders",
    sub: "All customer orders",
    group: "Operations",
    icon: <IconReceipt size={19} />,
    element: <OrdersPage />,
  },
  {
    path: "/payouts",
    label: "Payouts",
    title: "Payouts",
    sub: "Money owed to pharmacies",
    group: "Operations",
    icon: <IconStore size={19} />,
    element: <PayoutsPage />,
  },
  {
    path: "/support",
    label: "Support",
    title: "Support",
    sub: "FAQs and cases",
    group: "Support",
    icon: <IconHelp size={19} />,
    element: <SupportPage />,
  },
  {
    path: "/leads",
    label: "Leads",
    title: "Leads",
    sub: "Website forms",
    group: "Leads",
    icon: <IconGlobe size={19} />,
    element: <LeadsPage />,
  },
  {
    path: "/catalog",
    label: "Manage Catalog",
    title: "Manage Catalog",
    sub: "Drugs and FMCG",
    group: "Catalog",
    icon: <IconRx size={19} />,
    element: <CatalogPage />,
  },
  {
    path: "/inventory-prep",
    label: "Prepare Inventory",
    title: "Prepare Inventory",
    sub: "Opening stock",
    group: "Catalog",
    icon: <IconReceipt size={19} />,
    element: <PrepListPage />,
  },
  {
    path: "/app-sections",
    label: "App sections",
    title: "App sections",
    sub: "Mobile categories",
    group: "Catalog",
    icon: <IconRx size={19} />,
    element: <AppSectionsPage />,
  },
  {
    path: "/coupons",
    label: "Coupons",
    title: "Coupons",
    sub: "Customer discounts",
    group: "Coupons",
    icon: <IconTag size={19} />,
    element: <CouponsPage />,
  },
  {
    path: "/users",
    label: "Manage Staffs",
    title: "Manage Staffs",
    sub: "Platform staff",
    group: "Staff management",
    icon: <IconUsers size={19} />,
    element: <UsersPage />,
  },
];

export function navRoutes(account: Account | null | undefined): AppRoute[] {
  return appRoutes.filter((route) => {
    if (
      route.path === "/reviews" ||
      route.path === "/riders" ||
      route.path === "/rider-cash" ||
      route.path === "/payouts"
    )
      return canReview(account);
    if (
      route.path === "/prescriptions" ||
      route.path === "/order-prescriptions" ||
      route.path === "/medicine-requests"
    )
      return canReviewPrescriptions(account);
    if (route.path === "/orders") return canViewOrders(account);
    if (route.path === "/support" || route.path === "/leads") return canSupport(account);
    if (route.path === "/catalog" || route.path === "/app-sections")
      return canManageCatalog(account);
    if (route.path === "/coupons") return canManageCoupons(account);
    if (route.path === "/inventory-prep") return canPrepareInventory(account);
    if (route.path === "/users") return canManageUsers(account);
    return true;
  });
}
