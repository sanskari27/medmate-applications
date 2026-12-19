import { request } from "@/services/http";

export function downloadCsv(filename: string, csv: string) {
  const body = csv.startsWith("\uFEFF") ? csv : `\uFEFF${csv}`;
  const blob = new Blob([body], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

export async function saveServerCsv(filename: string, path: string) {
  downloadCsv(filename, await request<string>(path));
}
