import type { ReactNode } from "react";
import {
  IconCash,
  IconDashboard,
  IconReports,
  IconHelp,
  IconTruck,
  IconOffer,
  IconReceipt,
  IconStore,
  IconUser,
  IconUsers,
} from "@/components/ui/Icon";
import { DashboardPage } from "@/features/dashboard";
import { DistributorsPage } from "@/features/distributors";
import { InventoryPage } from "@/features/inventory";
import { OffersPage } from "@/features/offers";
import { ExpensesPage } from "@/features/expenses";
import { ReportsPage } from "@/features/reports";
import { BillingPage } from "@/features/billing";
import { OrderPrescriptionsPage } from "@/features/order-prescriptions";
import { OnlineOrdersPage } from "@/features/online-orders";
import { SalesPage } from "@/features/sales";
import { PatientsPage } from "@/features/patients";
import { DoctorsPage } from "@/features/doctors";
import { DepartmentsPage } from "@/features/departments";
import { WardsPage } from "@/features/wards";
import { PurchasesPage } from "@/features/purchases";
import { RacksPage } from "@/features/racks";
import { EmployeesPage } from "@/features/employees";
import { InvoiceSettingsPage } from "@/features/invoice-settings";
import { ProfilePage } from "@/features/profile";
import { SupportPage } from "@/features/support";
import { UsersPage } from "@/features/users";
import type { NavEntry } from "@/components/layout";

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
    path: "/order-prescriptions",
    label: "Order Prescriptions",
    title: "Order Prescriptions",
    sub: "Verify prescriptions for online orders",
    icon: <IconReceipt size={19} />,
    element: <OrderPrescriptionsPage />,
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
    icon: <IconReceipt size={19} />,
    element: <SalesPage />,
  },
  {
    path: "/patients",
    label: "CRM - Patients",
    title: "CRM - Patients",
    sub: "Customers and khata",
    icon: <IconUsers size={19} />,
    element: <PatientsPage />,
  },
  {
    path: "/doctors",
    label: "Doctors",
    title: "Doctors",
    sub: "Registration, consultation and documents",
    group: "Hospital",
    icon: <IconUsers size={19} />,
    element: <DoctorsPage />,
  },
  {
    path: "/departments",
    label: "Departments",
    title: "Departments",
    sub: "Names, codes and hierarchy",
    icon: <IconUsers size={19} />,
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
    icon: <IconReceipt size={19} />,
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
    icon: <IconStore size={19} />,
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
    icon: <IconReceipt size={19} />,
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
