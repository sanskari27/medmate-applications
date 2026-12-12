import type { StaffRole } from "@/libs/utils/users/model";

export type { PlatformStaff, StaffRole } from "@/libs/utils/users/model";

export type CreateStaffBody = {
  phone: string;
  displayName: string;
  subtypes: StaffRole[];
};

export type UpdateStaffBody = {
  displayName?: string;
  subtypes?: StaffRole[];
  disabled?: boolean;
};
