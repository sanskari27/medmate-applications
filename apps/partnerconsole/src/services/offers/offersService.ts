import type { Offer, OfferPayload } from "@/libs/utils/offersUtils/model";
import type { OnlineOffer } from "@/libs/utils/offersUtils/online";
import { request } from "@/services/http";

export function listOffers() {
  return request<{ offers: Offer[] }>("/pharmacy/offers");
}

export function createOffer(body: OfferPayload) {
  return request<{ offer: Offer }>("/pharmacy/offers", { method: "POST", body });
}

export function updateOffer(id: string, body: Partial<OfferPayload> & { active?: boolean }) {
  return request<{ offer: Offer }>(`/pharmacy/offers/${encodeURIComponent(id)}`, {
    method: "PATCH",
    body,
  });
}

export function deleteOffer(id: string) {
  return request<void>(`/pharmacy/offers/${encodeURIComponent(id)}`, { method: "DELETE" });
}

export function listOnlineOffers() {
  return request<{ coupons: OnlineOffer[] }>("/pharmacy/coupons");
}

export function createOnlineOffer(body: FormData) {
  return request<{ coupon: OnlineOffer }>("/pharmacy/coupons", { method: "POST", body });
}

export function updateOnlineOffer(id: string, body: FormData) {
  return request<{ coupon: OnlineOffer }>(`/pharmacy/coupons/${encodeURIComponent(id)}`, {
    method: "PUT",
    body,
  });
}
