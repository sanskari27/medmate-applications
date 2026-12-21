import { request } from "@/services/api";
import type { AppSection, AppSectionList, SectionSaveBody } from "@/libs/utils/appSections/model";

export const appSectionsService = {
  list() {
    return request<AppSectionList>("/api/v1/app-sections");
  },
  categories(q = "") {
    return request<{ categories: string[] }>("/api/v1/catalog/categories", {
      params: { q, limit: 20 },
    });
  },
  save(body: SectionSaveBody, id?: string) {
    return request<{ section: AppSection }>(
      id ? `/api/v1/app-sections/${id}` : "/api/v1/app-sections",
      {
        method: id ? "PUT" : "POST",
        body,
      },
    );
  },
};
