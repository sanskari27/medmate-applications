import { describe, expect, it } from "vitest";
import {
  draftFrom,
  sectionProblem,
  toSectionBody,
  type AppSection,
  type SectionDraft,
} from "./model";

function draft(overrides: Partial<SectionDraft> = {}): SectionDraft {
  return {
    title: "Everyday care",
    position: "1",
    published: false,
    categories: [
      {
        key: "pain",
        name: "Pain",
        images: ["http://127.0.0.1/pain.png", "  "],
      },
    ],
    ...overrides,
  };
}

describe("section drafts", () => {
  it("requires a name and a category, and allows a category with no images", () => {
    expect(sectionProblem(draft({ title: "  " }))).toBe("Name is required");
    expect(sectionProblem(draft({ position: "-1" }))).toBe("Position is not valid");
    expect(sectionProblem(draft({ categories: [] }))).toBe("Add a category");
    expect(
      sectionProblem(draft({ categories: [{ key: "pain", name: "Pain", images: [] }] })),
    ).toBeNull();
    expect(
      sectionProblem(draft({ categories: [{ key: "pain", name: "Pain", images: ["   "] }] })),
    ).toBeNull();
  });

  it("sends title, position, published, and category image urls", () => {
    expect(toSectionBody(draft())).toEqual({
      title: "Everyday care",
      position: 1,
      published: false,
      categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
    });
    expect(toSectionBody(draft({ position: "  ", title: "  Seasonal  " }))).toMatchObject({
      title: "Seasonal",
      position: 0,
    });
    expect(
      toSectionBody(
        draft({
          published: true,
          categories: [
            {
              key: "pain",
              name: " Pain ",
              images: [" http://127.0.0.1/pain.png ", ""],
            },
          ],
        }),
      ),
    ).toEqual({
      title: "Everyday care",
      position: 1,
      published: true,
      categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
    });
  });

  it("keeps a published section and the urls already on the draft", () => {
    const section: AppSection = {
      id: "section-1",
      title: "Seasonal",
      position: 2,
      published: true,
      categories: [
        {
          name: "Pain",
          images: [" http://127.0.0.1/pain.png "],
        },
      ],
    };
    expect(toSectionBody(draftFrom(section))).toEqual({
      title: "Seasonal",
      position: 2,
      published: true,
      categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
    });
    const omitted: AppSection = {
      id: "section-2",
      title: "Draft",
      position: 0,
      categories: [],
    };
    expect(draftFrom(omitted).published).toBe(false);
  });

  it("reads an image url from the list object", () => {
    const section: AppSection = {
      id: "section-3",
      title: "Care",
      position: 2,
      published: true,
      categories: [
        {
          name: "Pain",
          images: [{ id: "img-1", url: " http://127.0.0.1/pain.png " }, { url: "  " }, "ok.png"],
        },
      ],
    };
    expect(draftFrom(section).categories[0].images).toEqual([
      "http://127.0.0.1/pain.png",
      "ok.png",
    ]);
    expect(
      draftFrom({ ...section, categories: [{ name: "Pain", images: null as never }] }).categories[0]
        .images,
    ).toEqual([]);
    const missingUrl: AppSection = {
      ...section,
      categories: [{ name: "Pain", images: [{ id: "img-2" }] }],
    };
    expect(draftFrom(missingUrl).categories[0].images).toEqual([]);
  });

  it("rejects duplicate, empty, and oversized categories", () => {
    const categories = Array.from({ length: 13 }, (_, index) => ({
      key: String(index),
      name: `Category ${index}`,
      images: ["http://127.0.0.1/a.png"],
    }));
    expect(sectionProblem(draft({ categories }))).toBe("Too many categories");
    expect(sectionProblem(draft({ categories: [{ key: "a", name: "  ", images: [] }] }))).toBe(
      "Category is required",
    );
    expect(
      sectionProblem(
        draft({
          categories: [
            { key: "a", name: "Pain", images: [] },
            { key: "b", name: " pain ", images: [] },
          ],
        }),
      ),
    ).toBe("Category is already listed");
    expect(
      sectionProblem(
        draft({
          categories: [
            {
              key: "a",
              name: "Pain",
              images: Array.from({ length: 7 }, () => "http://127.0.0.1/a.png"),
            },
          ],
        }),
      ),
    ).toBe("Too many category images");
    expect(
      sectionProblem(
        draft({
          categories: [{ key: "a", name: "Pain", images: [`http://127.0.0.1/${"a".repeat(500)}`] }],
        }),
      ),
    ).toBe("Category image is not valid");
    expect(sectionProblem(draft({ position: "10001" }))).toBe("Position is not valid");
  });
});
