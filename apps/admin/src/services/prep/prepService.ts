import { request } from "@/services/api";
import type {
  LineBody,
  PrepCreatedResponse,
  PrepListResponse,
  PrepOneResponse,
  SearchResponse,
} from "@/libs/utils/prep/model";

export const prepService = {
  list() {
    return request<PrepListResponse>("/api/v1/inventory-prep");
  },
  read(id: string) {
    return request<PrepOneResponse>(`/api/v1/inventory-prep/${id}`);
  },
  create(name: string) {
    return request<PrepCreatedResponse>("/api/v1/inventory-prep", {
      method: "POST",
      body: { name },
    });
  },
  rename(id: string, name: string) {
    return request<PrepCreatedResponse>(`/api/v1/inventory-prep/${id}`, {
      method: "PATCH",
      body: { name },
    });
  },
  saveLines(id: string, lines: LineBody[]) {
    return request<PrepOneResponse>(`/api/v1/inventory-prep/${id}/lines`, {
      method: "PUT",
      body: { lines },
    });
  },
  remove(id: string) {
    return request<void>(`/api/v1/inventory-prep/${id}`, { method: "DELETE" });
  },
  exportCsv(id: string) {
    return request<string>(`/api/v1/inventory-prep/${id}/export`, {
      method: "POST",
      responseType: "text",
    });
  },
  search(q: string) {
    return request<SearchResponse>("/api/search", { params: { q, limit: 20 } });
  },
};
