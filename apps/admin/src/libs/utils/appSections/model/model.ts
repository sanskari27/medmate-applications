export type SectionImage = string | { id?: string; url?: string | null };

export type SectionCategory = {
  name: string;
  images: SectionImage[];
};

export type AppSection = {
  id: string;
  title: string;
  position: number;
  published?: boolean;
  categories: SectionCategory[];
};

export type AppSectionList = {
  sections: AppSection[];
};

export type DraftCategory = {
  key: string;
  name: string;
  images: string[];
};

export type SectionDraft = {
  title: string;
  position: string;
  published: boolean;
  categories: DraftCategory[];
};

export type SectionSaveBody = {
  title: string;
  position: number;
  published: boolean;
  categories: { name: string; images: string[] }[];
};

const CATEGORY_LIMIT = 12;
const IMAGE_LIMIT = 6;
const IMAGE_URL_LIMIT = 500;

export function imageUrls(images: SectionImage[] | null | undefined): string[] {
  if (!images) return [];
  return images.flatMap((image) => {
    const raw = typeof image === "string" ? image : image?.url;
    const trimmed = raw?.trim() ?? "";
    return trimmed ? [trimmed] : [];
  });
}

export function blankCategory(): DraftCategory {
  return { key: crypto.randomUUID(), name: "", images: [] };
}

export function blankDraft(position: number): SectionDraft {
  return {
    title: "",
    position: String(position),
    published: false,
    categories: [blankCategory()],
  };
}

export function draftFrom(section: AppSection): SectionDraft {
  return {
    title: section.title,
    position: String(section.position),
    published: section.published ?? false,
    categories: section.categories.map((category) => ({
      key: crypto.randomUUID(),
      name: category.name,
      images: imageUrls(category.images),
    })),
  };
}

export function sectionProblem(draft: SectionDraft): string | null {
  if (!draft.title.trim()) return "Name is required";
  const position = draft.position.trim();
  if (!/^\d+$/.test(position) || Number(position) > 10000) return "Position is not valid";
  if (draft.categories.length === 0) return "Add a category";
  if (draft.categories.length > CATEGORY_LIMIT) return "Too many categories";
  const names = new Set<string>();
  for (const category of draft.categories) {
    const name = category.name.trim().toLowerCase();
    if (!name) return "Category is required";
    if (names.has(name)) return "Category is already listed";
    names.add(name);
    const urls = imageUrls(category.images);
    if (urls.length > IMAGE_LIMIT) return "Too many category images";
    if (urls.some((url) => url.length > IMAGE_URL_LIMIT)) return "Category image is not valid";
  }
  return null;
}

export function toSectionBody(draft: SectionDraft): SectionSaveBody {
  const position = draft.position.trim();
  return {
    title: draft.title.trim(),
    position: position ? Number(position) : 0,
    published: draft.published,
    categories: draft.categories.map((category) => ({
      name: category.name.trim(),
      images: imageUrls(category.images),
    })),
  };
}
