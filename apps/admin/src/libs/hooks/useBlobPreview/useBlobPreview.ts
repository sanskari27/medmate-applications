import { useEffect, useRef, useState } from "react";
import { problemMessage } from "@/libs/utils/problemMessage";

export type BlobPreview = {
  src: string | null;
  contentType: string;
  error: string | null;
  loading: boolean;
};

const NONE: BlobPreview = { src: null, contentType: "", error: null, loading: false };

/** Loads one private file and holds an address for it until the key changes. No key, no file. */
export function useBlobPreview(
  key: string | null,
  load: () => Promise<Blob>,
  failed = "Could not open this file",
): BlobPreview {
  const latest = useRef(load);
  latest.current = load;
  const [preview, setPreview] = useState<BlobPreview>(NONE);

  useEffect(() => {
    if (key === null) {
      setPreview(NONE);
      return;
    }
    let open = true;
    let src = "";
    setPreview({ ...NONE, loading: true });
    latest.current().then(
      (blob) => {
        if (!open) return;
        src = URL.createObjectURL(blob);
        setPreview({ src, contentType: blob.type, error: null, loading: false });
      },
      (error: unknown) => {
        if (open) setPreview({ ...NONE, error: problemMessage(error, failed) });
      },
    );
    return () => {
      open = false;
      if (src) URL.revokeObjectURL(src);
    };
  }, [key, failed]);

  return preview;
}
