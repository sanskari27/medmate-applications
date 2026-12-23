import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Box, Button, Field, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { useStoredFile } from "@/libs/utils/storedImage";

type DocumentFieldProps = {
  label: string;
  accept: string;
  file?: File;
  stored: boolean;
  storedUrl?: string;
  contentType?: string;
  locked?: boolean;
  onFile?: (file: File) => void;
  onRemove?: () => void;
  layout?: "row" | "logo" | "inline";
};

export function DocumentField({
  label,
  accept,
  file,
  stored,
  storedUrl,
  contentType,
  locked = false,
  onFile,
  onRemove,
  layout = "row",
}: DocumentFieldProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const preview = usePreview(file);
  const storedFile = useStoredFile(!file && stored ? storedUrl : undefined);
  const storedSrc = storedFile.src;
  const fileSrc = preview ?? storedSrc;
  const image = isImage(file, contentType);
  const shown = image ? fileSrc : undefined;
  const attached = Boolean(file) || stored;
  const pdf = isPdf(file, contentType);
  const [previewing, setPreviewing] = useState(false);
  function onPick(event: ChangeEvent<HTMLInputElement>) {
    const picked = event.target.files?.[0];
    event.target.value = "";
    if (picked) onFile?.(picked);
  }
  function open() {
    inputRef.current?.click();
  }
  const input = locked ? null : (
    <input ref={inputRef} type="file" accept={accept} className="sr-only" onChange={onPick} />
  );
  const previewButton =
    attached && (fileSrc || storedUrl || file) ? (
      <Button type="button" variant="ghost" size="sm" onClick={() => setPreviewing(true)}>
        Preview
      </Button>
    ) : null;
  const overlay = previewing ? (
    <FilePreview
      label={label}
      src={fileSrc ?? null}
      failed={!file && storedFile.failed}
      contentType={file?.type || contentType || ""}
      onClose={() => setPreviewing(false)}
    />
  ) : null;
  if (layout === "inline") {
    return (
      <Stack direction="row" align="center" gap={2} className="min-h-[38px]">
        {input}
        {attached ? (
          <>
            {shown ? (
              <img src={shown} alt="" className="h-9 max-w-[72px] object-contain" />
            ) : (
              <Text
                as="span"
                title={file?.name ?? (stored ? "File attached" : undefined)}
                className="truncate text-13 font-bold text-mid"
              >
                {pdf || stored ? "File attached" : file?.name}
              </Text>
            )}
            {previewButton}
            {locked ? null : (
              <Button type="button" variant="ghost" size="sm" onClick={open}>
                Replace
              </Button>
            )}
          </>
        ) : locked ? (
          <Text as="span" className="text-13 text-muted">
            —
          </Text>
        ) : (
          <Button type="button" variant="ghost" size="sm" onClick={open}>
            Attach
          </Button>
        )}
        {overlay}
      </Stack>
    );
  }
  if (layout === "logo") {
    return (
      <Box className="shrink-0">
        {input}
        <button
          type="button"
          aria-label={attached ? "Replace logo" : "Upload logo"}
          onClick={open}
          className={cn(
            "grid h-[92px] w-[92px] place-items-center overflow-hidden rounded-[14px] border border-dashed border-line-2 p-0",
            shown ? "bg-ink" : "bg-wash-2",
          )}
        >
          {shown ? (
            <img src={shown} alt="" className="h-full w-full object-contain" />
          ) : (
            <Text as="span" className="text-xs text-muted">
              {stored ? "Attached" : "Logo"}
            </Text>
          )}
        </button>
        {previewButton}
        {attached && onRemove ? (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={onRemove}
            className="mt-1.5 w-[92px]"
          >
            Remove
          </Button>
        ) : null}
        {overlay}
      </Box>
    );
  }
  return (
    <Field label={label}>
      {input}
      {attached ? (
        <Stack direction="row" align="center" gap={2}>
          {shown ? (
            <img src={shown} alt="" className="max-h-[90px] max-w-[220px] object-contain" />
          ) : (
            <Text
              as="span"
              title={file?.name ?? (stored ? "File attached" : undefined)}
              className="max-w-[220px] truncate text-13 font-bold text-mid"
            >
              {pdf || stored ? "File attached" : file?.name}
            </Text>
          )}
          {previewButton}
          {locked ? null : (
            <Button type="button" variant="ghost" size="sm" onClick={open}>
              Replace
            </Button>
          )}
          {onRemove ? (
            <Button type="button" variant="ghost" size="sm" onClick={onRemove}>
              Remove
            </Button>
          ) : null}
        </Stack>
      ) : (
        <Button type="button" variant="ghost" size="sm" onClick={open}>
          Attach
        </Button>
      )}
      {overlay}
    </Field>
  );
}

function FilePreview({
  label,
  src,
  failed,
  contentType,
  onClose,
}: {
  label: string;
  src: string | null;
  failed: boolean;
  contentType: string;
  onClose: () => void;
}) {
  return (
    <Box
      className="fixed inset-0 z-[100] grid place-items-center bg-[#10301d66] p-6"
      onClick={onClose}
    >
      <Stack
        role="dialog"
        aria-label={`Preview ${label}`}
        className="w-full max-w-[720px] gap-3 rounded-lg bg-paper p-5 shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Text className="text-sm font-bold">{label}</Text>
        {failed ? (
          <Text className="text-13 font-bold text-rose">Could not open this file</Text>
        ) : !src ? (
          <Text className="text-13 text-muted">Opening file</Text>
        ) : contentType.startsWith("image/") ? (
          <img src={src} alt={label} className="max-h-[480px] w-full object-contain" />
        ) : contentType === "application/pdf" ? (
          <iframe title={label} src={src} className="h-[480px] w-full bg-paper" />
        ) : (
          <Text className="text-13 text-muted">This file cannot be previewed.</Text>
        )}
        <Button type="button" variant="ghost" onClick={onClose}>
          Close
        </Button>
      </Stack>
    </Box>
  );
}

function usePreview(file?: File) {
  const [preview, setPreview] = useState<string | null>(null);
  useEffect(() => {
    if (!file) {
      setPreview(null);
      return;
    }
    const url = URL.createObjectURL(file);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [file]);
  return preview;
}

function isPdf(file: File | undefined, contentType: string | undefined) {
  if (file) return file.type === "application/pdf";
  return contentType === "application/pdf";
}

function isImage(file: File | undefined, contentType: string | undefined) {
  if (file) return Boolean(file.type?.startsWith("image/"));
  return Boolean(contentType?.startsWith("image/"));
}
