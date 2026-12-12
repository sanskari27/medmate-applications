import type { ReactNode } from "react";
import {
  IconBox,
  IconCash,
  IconCredit,
  IconDashboard,
  IconDoc,
  IconHistory,
  IconReports,
  IconHelp,
  IconTruck,
  IconOffer,
  IconReceipt,
  IconRx,
  IconSettings,
  IconStore,
  IconTag,
  IconUser,
  IconUsers,
} from "@/components/atoms/Icon";
import { BillingPage } from "@/screens/billing";
import { DashboardPage } from "@/screens/dashboard";
import { DepartmentsPage } from "@/screens/departments";
import { DistributorsPage } from "@/screens/distributors";
import { DoctorsPage } from "@/screens/doctors";
import { EmployeesPage } from "@/screens/employees";
import { ExpensesPage } from "@/screens/expenses";
import { InventoryPage } from "@/screens/inventory";
import { InvoiceSettingsPage } from "@/screens/invoice-settings";
import { OffersPage } from "@/screens/offers";
import { OnlineOrdersPage } from "@/screens/online-orders";
import { PatientsPage } from "@/screens/patients";
import { ProfilePage } from "@/screens/profile";
import { PurchasesPage } from "@/screens/purchases";
import { RacksPage } from "@/screens/racks";
import { ReportsPage } from "@/screens/reports";
import { SalesPage } from "@/screens/sales";
import { SupportPage } from "@/screens/support";
import { UsersPage } from "@/screens/users";
import { WardsPage } from "@/screens/wards";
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
    sub: "Cash counter",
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
    label: "CRM - Patients",
    title: "CRM - Patients",
    sub: "Customers and khata",
    icon: <IconCredit size={19} />,
    element: <PatientsPage />,
  },
  {
    path: "/doctors",
    label: "Doctors",
    title: "Doctors",
    sub: "Registration, consultation and documents",
    group: "Hospital",
    icon: <IconRx size={19} />,
    element: <DoctorsPage />,
  },
  {
    path: "/departments",
    label: "Departments",
    title: "Departments",
    sub: "Names, codes and hierarchy",
    icon: <IconDoc size={19} />,
    element: <DepartmentsPage />,
  },
  {
    path: "/wards",
    label: "IPD · Wards",
    title: "IPD · Wards",
    sub: "In-patient wards, beds & dispensing",
    icon: <IconStore size={19} />,
    element: <WardsPage />,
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
