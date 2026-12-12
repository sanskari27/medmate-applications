import { request } from "@/services/api";
import type { AppSection, AppSectionList } from "@/libs/utils/appSections/model";

export const appSectionsService = {
  list() {
    return request<AppSectionList>("/api/v1/app-sections");
  },
  categories() {
    return request<{ categories: string[] }>("/api/v1/catalog/categories");
  },
  save(body: FormData, id?: string) {
    return request<{ section: AppSection }>(
      id ? `/api/v1/app-sections/${id}` : "/api/v1/app-sections",
      {
        method: id ? "PUT" : "POST",
        body,
      },
    );
  },
  remove(id: string) {
    return request<void>(`/api/v1/app-sections/${id}`, { method: "DELETE" });
  },
};
