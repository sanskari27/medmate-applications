import { useEffect, useState } from "react";
import { request } from "@/services/http";

export function useStoredImage(source: string | null | undefined) {
  return useStoredFile(source).src;
}

export function useStoredFile(source: string | null | undefined) {
  const remote = Boolean(source && !source.startsWith("/"));
  const [resolved, setResolved] = useState<string | undefined>(remote ? source! : undefined);
  const [failed, setFailed] = useState(false);
  const [type, setType] = useState("");

  useEffect(() => {
    if (!source) {
      setResolved(undefined);
      setFailed(false);
      return;
    }
    if (!source.startsWith("/")) {
      setResolved(source);
      setFailed(false);
      return;
    }
    let objectUrl: string | undefined;
    let aborted = false;
    setResolved(undefined);
    setFailed(false);
    void request<Blob>(source, { responseType: "blob" })
      .then((blob) => {
        if (aborted) return;
        objectUrl = URL.createObjectURL(blob);
        setType(blob.type);
        setResolved(objectUrl);
      })
      .catch(() => {
        if (!aborted) {
          setResolved(undefined);
          setFailed(true);
        }
      });
    return () => {
      aborted = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [source]);

  return { src: resolved, failed, type };
}
