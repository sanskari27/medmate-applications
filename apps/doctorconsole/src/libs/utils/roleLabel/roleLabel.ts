type RoleAccount = {
  accountType: "admin" | "user";
  role: "master" | "admin" | "reception" | "nurse" | "lab" | "accounts" | null;
};

export function roleLabel(account: RoleAccount | null | undefined): string {
  if (!account) return "Clinic";
  if (account.accountType === "admin") return "Platform admin";
  switch (account.role) {
    case "master":
      return "Master";
    case "admin":
      return "Admin";
    case "reception":
      return "Reception";
    case "nurse":
      return "Nurse";
    case "lab":
      return "Lab";
    case "accounts":
      return "Accounts";
    default:
      return "Clinic";
  }
}
