import { useState } from "react";
import { Text } from "@medmate/ui";

/** The Customer app's own tile colours, so the preview matches the phone. */
const looks = [
  {
    name: "Light",
    page: "bg-[#F4F8F5] text-[#14201A]",
    tile: "from-[#F4FBF6] to-[#D9F0E1]",
  },
  {
    name: "Dark",
    page: "bg-[#0C1410] text-[#E6EEE9]",
    tile: "from-[#E2EDE6] to-[#C9DDD0]",
  },
];

/** How the app draws a category: its first image on a mint tile, with the name below. */
export function TilePreview({ name, url }: { name: string; url: string | undefined }) {
  const [failedUrl, setFailedUrl] = useState<string>();

  if (!url) {
    return (
      <Text
        role="status"
        className="justify-self-start rounded-md bg-amber-bg px-2 py-1 text-[12.5px] font-bold text-ink"
      >
        No image, so the app hides this category. Add an image URL to show it.
      </Text>
    );
  }

  return (
    <div className="grid gap-2">
      <div className="flex gap-2">
        {looks.map((look) => (
          <figure
            key={look.name}
            aria-label={`${look.name} preview`}
            className={`m-0 grid w-[104px] justify-items-center gap-1.5 rounded-lg p-3 ${look.page}`}
          >
            <span className={`block size-20 rounded-[16px] bg-linear-to-b p-2 ${look.tile}`}>
              <img
                src={url}
                alt=""
                className="size-full object-contain mix-blend-multiply"
                onError={() => setFailedUrl(url)}
              />
            </span>
            <figcaption className="line-clamp-2 text-center text-[12px]">
              {name || "Category"}
            </figcaption>
          </figure>
        ))}
      </div>
      {failedUrl === url ? (
        <Text
          role="status"
          className="justify-self-start rounded-md bg-amber-bg px-2 py-1 text-[12.5px] font-bold text-ink"
        >
          This image did not load. Check the first link, or shoppers may see an empty tile.
        </Text>
      ) : null}
    </div>
  );
}
