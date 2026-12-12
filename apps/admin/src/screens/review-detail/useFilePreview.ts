import { useEffect, useState } from "react";
import { useAppDispatch } from "@/store";
import { readReviewDocument } from "@/store/slices/reviews";
import type { ApplicationDocument } from "@/libs/types/reviews";
import { isRemoteFile } from "@/libs/utils/reviews/reviewModel";
import { problemMessage } from "@/libs/utils/problemMessage";

export function useFilePreview(document: ApplicationDocument | null): {
  src: string | null;
  error: string | null;
  loading: boolean;
} {
  const remote = document ? isRemoteFile(document.url) : false;
  const path = document && !remote ? document.url : "";
  const dispatch = useAppDispatch();
  const [blob, setBlob] = useState<Blob | null>(null);
  const [blobError, setBlobError] = useState<string | null>(null);
  const [blobLoading, setBlobLoading] = useState(false);
  useEffect(() => {
    if (path.length === 0) {
      setBlob(null);
      setBlobError(null);
      setBlobLoading(false);
      return;
    }
    let cancelled = false;
    setBlob(null);
    setBlobLoading(true);
    setBlobError(null);
    void dispatch(readReviewDocument(path))
      .unwrap()
      .then((next: Blob) => {
        if (!cancelled) setBlob(next);
      })
      .catch((error: unknown) => {
        if (!cancelled)
          setBlobError(typeof error === "string" ? error : "Could not open this file");
      })
      .finally(() => {
        if (!cancelled) setBlobLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, path]);
  const query = {
    data: blob,
    currentData: blob,
    error: blobError,
    isError: blobError != null,
    isLoading: blobLoading,
    isFetching: blobLoading,
  };
  const [objectUrl, setObjectUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!blob) {
      setObjectUrl(null);
      return;
    }
    const next = URL.createObjectURL(blob);
    setObjectUrl(next);
    return () => URL.revokeObjectURL(next);
  }, [blob]);

  if (!document) return { src: null, error: null, loading: false };
  if (remote) return { src: document.url, error: null, loading: false };
  return {
    src: objectUrl,
    error: query.isError ? problemMessage(query.error, "Could not open this file") : null,
    loading: query.isLoading || query.isFetching,
  };
}
