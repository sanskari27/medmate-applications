import { Text } from "@medmate/ui";
import { useBlobPreview } from "@/libs/hooks/useBlobPreview";

/** Opens one private file and shows it. Another `fileKey` opens another file. */
export function DocumentPreview({
  fileKey,
  label,
  load,
  contentType,
  failed,
}: {
  fileKey: string;
  label: string;
  load: () => Promise<Blob>;
  /** Leave it out to use the type of the file itself. */
  contentType?: string | null;
  failed?: string;
}) {
  const { src, error, contentType: own } = useBlobPreview(fileKey, load, failed);
  const type = contentType ?? own;
  return (
    <div className="grid min-h-[200px] place-items-center overflow-hidden rounded-sm border border-line bg-wash-2">
      {error ? (
        <Text role="alert" className="px-4 text-center text-[13px] font-semibold text-rose-ink">
          {error}
        </Text>
      ) : !src ? (
        <Text className="text-[13px] text-muted">Opening file</Text>
      ) : type.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[640px] w-full object-contain" />
      ) : type === "application/pdf" ? (
        <iframe title={label} src={src} className="h-[640px] w-full bg-paper" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This file cannot be previewed.
        </Text>
      )}
    </div>
  );
}

/** Shows every page of a prescription. */
export function DocumentPages({
  fileKey,
  name,
  count: given,
  contentType,
  load,
}: {
  fileKey: string;
  name: string;
  /** An older order gives no count and has one page. */
  count: number | undefined;
  /** The type of the first page. The other pages say their own. */
  contentType: string;
  load: (page: number) => Promise<Blob>;
}) {
  const count = Math.max(given ?? 1, 1);
  return (
    <div className="grid gap-4">
      {Array.from({ length: count }, (_, page) => (
        <figure key={page} className="m-0 grid gap-1.5">
          {count > 1 ? (
            <figcaption className="text-[12.5px] text-muted">
              Page {page + 1} of {count}
            </figcaption>
          ) : null}
          <DocumentPreview
            fileKey={`${fileKey}/${page}`}
            label={count > 1 ? `${name}, page ${page + 1}` : name}
            contentType={page === 0 ? contentType : null}
            load={() => load(page)}
          />
        </figure>
      ))}
    </div>
  );
}
