import type { ReactNode } from "react";
import {
  IconBox,
  IconCash,
  IconCredit,
  IconDashboard,
  IconHistory,
  IconReports,
  IconHelp,
  IconTruck,
  IconOffer,
  IconReceipt,
  IconSettings,
  IconStore,
  IconTag,
  IconUser,
  IconUsers,
} from "@/components/atoms/Icon";
import { BillingPage } from "@/screens/billing";
import { DashboardPage } from "@/screens/dashboard";
import { DistributorsPage } from "@/screens/distributors";
import { EmployeesPage } from "@/screens/employees";
import { ExpensesPage } from "@/screens/expenses";
import { InventoryPage } from "@/screens/inventory";
import { InvoiceSettingsPage } from "@/screens/invoice-settings";
import { OffersPage } from "@/screens/offers";
import { OnlineOrdersPage } from "@/screens/online-orders";
import { HospitalsPage } from "@/screens/hospitals";
import { PatientsPage } from "@/screens/patients";
import { ProfilePage } from "@/screens/profile";
import { PurchasesPage } from "@/screens/purchases";
import { RacksPage } from "@/screens/racks";
import { ReportsPage } from "@/screens/reports";
import { SalesPage } from "@/screens/sales";
import { SupportPage } from "@/screens/support";
import { UsersPage } from "@/screens/users";
import type { NavEntry } from "@/components/organisms/shell";

export type AppRoute = NavEntry & { element: ReactNode };

export const appRoutes: AppRoute[] = [
  {
    path: "/dashboard",
    label: "Dashboard",
    title: "Dashboard",
    sub: "Today at a glance",
    icon: <IconDashboard size={19} />,
    element: <DashboardPage />,
  },
  {
    path: "/billing",
    label: "Billing",
    title: "Billing",
    sub: "Scan products, settle the bill at the counter",
    group: "Counter",
    icon: <IconReceipt size={19} />,
    element: <BillingPage />,
  },
  {
    path: "/online-orders",
    label: "Online Orders",
    title: "Online Orders",
    sub: "Accept or reject customer orders",
    icon: <IconTruck size={19} />,
    element: <OnlineOrdersPage />,
  },
  {
    path: "/sales",
    label: "Sales",
    title: "Sales",
    sub: "Every sale, day one to date",
    icon: <IconHistory size={19} />,
    element: <SalesPage />,
  },
  {
    path: "/patients",
    label: "CRM - Customers",
    title: "CRM - Customers",
    sub: "Customers and khata",
    icon: <IconCredit size={19} />,
    element: <PatientsPage />,
  },
  {
    path: "/hospitals",
    label: "Hospitals",
    title: "Hospitals",
    sub: "Accounts and outstanding",
    icon: <IconStore size={19} />,
    element: <HospitalsPage />,
  },
  {
    path: "/hospital-billing",
    label: "Hospital Billing",
    title: "Hospital Billing",
    sub: "Sell to a hospital at purchase rate",
    icon: <IconReceipt size={19} />,
    element: <BillingPage mode="hospital" />,
  },
  {
    path: "/hospital-sales",
    label: "Hospital Sales",
    title: "Hospital Sales",
    sub: "Hospital invoices and returns",
    icon: <IconHistory size={19} />,
    element: <SalesPage lockedChannel="hospital" />,
  },
  {
    path: "/distributors",
    label: "Distributors",
    title: "Distributors",
    sub: "Your distributor & supplier directory",
    group: "Catalogue",
    icon: <IconTruck size={19} />,
    element: <DistributorsPage />,
  },
  {
    path: "/purchases",
    label: "Purchases",
    title: "Purchases",
    sub: "Distributor bills and returns",
    icon: <IconBox size={19} />,
    element: <PurchasesPage />,
  },
  {
    path: "/inventory",
    label: "Inventory",
    title: "Inventory",
    sub: "Stock, batches and expiry",
    icon: <IconStore size={19} />,
    element: <InventoryPage />,
  },
  {
    path: "/racks",
    label: "Rack & Locations",
    title: "Rack & Locations",
    sub: "Where each medicine is stored on the shelves",
    icon: <IconTag size={19} />,
    element: <RacksPage />,
  },
  {
    path: "/offers",
    label: "Offers",
    title: "Offers",
    sub: "Discounts & promotions",
    icon: <IconOffer size={19} />,
    element: <OffersPage />,
  },
  {
    path: "/expenses",
    label: "Expenses",
    title: "Expenses",
    sub: "Track business spend & categories",
    icon: <IconCash size={19} />,
    element: <ExpensesPage />,
  },
  {
    path: "/reports",
    label: "Reports",
    title: "Reports",
    sub: "Sales & GST summary",
    icon: <IconReports size={19} />,
    element: <ReportsPage />,
  },
  {
    path: "/employees",
    label: "Employees",
    title: "Employees",
    sub: "Team records, payroll & bank details",
    group: "Management",
    icon: <IconUsers size={19} />,
    element: <EmployeesPage />,
  },
  {
    path: "/invoice-settings",
    label: "Invoice Settings",
    title: "Invoice Settings",
    sub: "Customise your GST invoice",
    icon: <IconSettings size={19} />,
    element: <InvoiceSettingsPage />,
  },
  {
    path: "/users",
    label: "Manage Users",
    title: "Manage Users",
    sub: "Staff & access",
    icon: <IconUsers size={19} />,
    element: <UsersPage />,
  },
  {
    path: "/profile",
    label: "Profile",
    title: "Profile",
    sub: "Edit your pharmacy details — shown on invoices & reports",
    icon: <IconUser size={19} />,
    element: <ProfilePage />,
  },
  {
    path: "/support",
    label: "Help & Support",
    title: "Help & Support",
    sub: "FAQs, tickets & contact",
    icon: <IconHelp size={19} />,
    element: <SupportPage />,
  },
];
