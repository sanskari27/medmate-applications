/** Local and unknown hosts still accept both admin and staff. */
export function loginAccountType(host: string): "admin" | "staff" | "platform" {
  if (host === "admin.medmate.in") return "admin";
  if (host === "team.medmate.in") return "staff";
  return "platform";
}
