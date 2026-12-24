import type { RoleGuideState } from "./roleGuideTypes";

export const selectRoleGuide = (state: { roleGuide: RoleGuideState }) => state.roleGuide.guide;
