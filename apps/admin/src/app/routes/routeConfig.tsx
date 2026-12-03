import type { ReactNode } from "react";
import type { NavEntry } from "@/components/layout";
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
} from "@/components/ui/Icon";
import type { Account } from "@/types";
import {
  canManageCatalog,
  canManageCoupons,
  canManageUsers,
  canPrepareInventory,
  canReview,
  canReviewPrescriptions,
  canSupport,
  canViewOrders,
} from "@/features/authentication";
import { AppSectionsPage } from "@/features/appSections";
import { CatalogPage } from "@/features/catalog";
import { CouponsPage } from "@/features/coupons";
import { PrepListPage } from "@/features/prep";
import { DashboardPage } from "@/features/dashboard";
import { LeadsPage } from "@/features/leads";
import { PharmaciesPage } from "@/features/pharmacies";
import { OrderPrescriptionsPage } from "@/features/order-prescriptions";
import { OrdersPage } from "@/features/orders";
import { PrescriptionsPage } from "@/features/prescriptions";
import { MedicineRequestsPage } from "@/features/requests";
import { ReviewsPage } from "@/features/reviews";
import { RidersPage } from "@/features/riders";
import { SupportPage } from "@/features/support";
import { UsersPage } from "@/features/users";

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
    if (route.path === "/reviews" || route.path === "/riders") return canReview(account);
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
