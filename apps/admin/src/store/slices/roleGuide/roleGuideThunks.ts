import { roleGuideService } from "@/services/roleGuide";
import { loadThunk } from "@/store/loadThunk";

export const fetchRoleGuide = loadThunk(
  "roleGuide/fetch",
  (_unused: void) => roleGuideService.get(),
  "Could not load the role guide",
);
