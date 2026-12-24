export function pharmacyRoleLabel(role: string | null | undefined): string {
  if (role === "owner") return "Pharmacy owner";
  if (role === "staff") return "Pharmacy staff";
  return "Pharmacy";
}
