import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { appSectionsService } from "@/services/appSections";
import { appSectionsReducer } from "./appSectionsSlice";
import { deleteAppSection, fetchAppSections, saveAppSection } from "./appSectionsThunks";
vi.mock("@/services/appSections", () => ({
  appSectionsService: {
    list: vi.fn(),
    categories: vi.fn(),
    save: vi.fn(),
    remove: vi.fn(),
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

  it("saves and deletes a section", async () => {
    vi.mocked(appSectionsService.list).mockResolvedValue({ sections: [] });
    vi.mocked(appSectionsService.save).mockResolvedValue({ section: { id: "s1" } as never });
    vi.mocked(appSectionsService.remove).mockResolvedValue(undefined);
    const store = configureStore({ reducer: { appSections: appSectionsReducer } });
    await store.dispatch(saveAppSection({ body: new FormData() }));
    await store.dispatch(saveAppSection({ id: "s1", body: new FormData() }));
    expect(store.getState().appSections.save.status).toBe("succeeded");
    await store.dispatch(deleteAppSection("s1"));
    expect(store.getState().appSections.remove.status).toBe("succeeded");
    vi.mocked(appSectionsService.save).mockRejectedValue(new Error("down"));
    vi.mocked(appSectionsService.remove).mockRejectedValue(new Error("down"));
    await store.dispatch(saveAppSection({ body: new FormData() }));
    await store.dispatch(deleteAppSection("s1"));
    expect(store.getState().appSections.save.error).toBe("Could not save this section");
    expect(store.getState().appSections.remove.error).toBe("Could not delete this section");
  });
});
