import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { appSectionsService } from "@/services/appSections";
import { appSectionsReducer } from "./appSectionsSlice";
import { fetchAppSections, saveAppSection } from "./appSectionsThunks";
vi.mock("@/services/appSections", () => ({
  appSectionsService: {
    list: vi.fn(),
    categories: vi.fn(),
    save: vi.fn(),
  },
}));
describe("appSections slice", () => {
  it("stores sections after a successful load", async () => {
    vi.mocked(appSectionsService.list).mockResolvedValue({ sections: [] });
    const store = configureStore({ reducer: { appSections: appSectionsReducer } });
    await store.dispatch(fetchAppSections());
    expect(store.getState().appSections.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(appSectionsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { appSections: appSectionsReducer } });
    await store.dispatch(fetchAppSections());
    expect(store.getState().appSections.list.error).toBe("Not available");
  });

  it("saves a section", async () => {
    vi.mocked(appSectionsService.list).mockResolvedValue({ sections: [] });
    vi.mocked(appSectionsService.save).mockResolvedValue({ section: { id: "s1" } as never });
    const store = configureStore({ reducer: { appSections: appSectionsReducer } });
    const body = {
      title: "Seasonal",
      position: 0,
      published: false,
      categories: [{ name: "Pain", images: [] as string[] }],
    };
    await store.dispatch(saveAppSection({ body }));
    await store.dispatch(saveAppSection({ id: "s1", body }));
    expect(appSectionsService.save).toHaveBeenNthCalledWith(1, body, undefined);
    expect(appSectionsService.save).toHaveBeenNthCalledWith(2, body, "s1");
    expect(store.getState().appSections.save.status).toBe("succeeded");
    vi.mocked(appSectionsService.save).mockRejectedValue(new Error("down"));
    await store.dispatch(saveAppSection({ body }));
    expect(store.getState().appSections.save.error).toBe("Could not save this section");
  });
});
