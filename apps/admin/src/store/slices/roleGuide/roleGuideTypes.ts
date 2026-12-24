import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RoleGuide } from "@/libs/types/roleGuide";

export type RoleGuideState = { guide: AsyncState<RoleGuide> };

export const roleGuideInitialState: RoleGuideState = { guide: idle() };
