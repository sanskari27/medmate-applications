import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Box, Button, Stack, Text, type ButtonProps } from "@medmate/ui";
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
  layout: "banner" | "logo" | "inline";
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
  layout,
}: DocumentFieldProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const picked = usePickedSrc(file);
  const storedFile = useStoredFile(!file && stored ? storedUrl : undefined);
  const fileSrc = picked ?? storedFile.src;
  const image = isImage(file, contentType);
  const shown = image ? fileSrc : undefined;
  const attached = Boolean(file) || stored;
  const fileText = file ? file.name : "File attached";
  const [previewing, setPreviewing] = useState(false);
  function onPick(event: ChangeEvent<HTMLInputElement>) {
    const next = event.target.files?.[0];
    event.target.value = "";
    if (next) onFile?.(next);
  }
  function open() {
    inputRef.current?.click();
  }
  const input = locked ? null : (
    <input ref={inputRef} type="file" accept={accept} className="sr-only" onChange={onPick} />
  );
  function action(verb: string, onClick: () => void, look: ButtonProps = {}) {
    return (
      <Button
        type="button"
        variant="ghost"
        size="sm"
        aria-label={`${verb} ${label}`}
        onClick={onClick}
        {...look}
      >
        {verb}
      </Button>
    );
  }
  function preview(look?: ButtonProps) {
    return fileSrc || storedUrl || file ? action("Preview", () => setPreviewing(true), look) : null;
  }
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
      <Stack direction="row" align="center" wrap gap={2} className="min-h-[38px]">
        {input}
        {attached ? (
          <>
            {shown ? (
              <img src={shown} alt="" className="h-9 max-w-[72px] object-contain" />
            ) : (
              <Text
                as="span"
                title={fileText}
                className="max-w-[150px] truncate text-13 font-bold text-mid"
              >
                {fileText}
              </Text>
            )}
            {preview()}
            {locked ? null : action("Replace", open)}
          </>
        ) : locked ? (
          <Text as="span" variant="muted">
            Not added
          </Text>
        ) : (
          action("Attach", open)
        )}
        {overlay}
      </Stack>
    );
  }
  if (layout === "logo") {
    const link: ButtonProps = { variant: "link", className: "text-xs" };
    return (
      <Box className="relative -mt-9 w-[104px] shrink-0">
        {input}
        <button
          type="button"
          aria-label={attached ? "Replace logo" : "Upload logo"}
          onClick={open}
          className="grid h-[104px] w-[104px] cursor-pointer place-items-center overflow-hidden rounded-lg border-4 border-paper bg-wash p-0 shadow-sm hover:bg-wash-2 focus-visible:shadow-focus focus-visible:outline-none"
        >
          {shown ? (
            <img src={shown} alt="" className="h-full w-full object-contain" />
          ) : (
            <Text as="span" className="text-xs font-bold text-mid">
              {attached ? "Attached" : "Add logo"}
            </Text>
          )}
        </button>
        {attached ? (
          <Stack direction="row" justify="center" gap={2} className="pt-1.5">
            {preview(link)}
            {onRemove ? action("Remove", onRemove, link) : null}
          </Stack>
        ) : null}
        {overlay}
      </Box>
    );
  }
  return (
    <Box className="relative grid h-32 place-items-center bg-wash md:h-44">
      {input}
      {shown ? (
        <img src={shown} alt="" className="absolute inset-0 h-full w-full object-cover" />
      ) : (
        <Text variant="muted">{attached ? fileText : "No store banner yet"}</Text>
      )}
      <Stack direction="row" gap={2} className="absolute top-3 right-3">
        {attached ? (
          <>
            {preview()}
            {action("Replace", open)}
            {onRemove ? action("Remove", onRemove) : null}
          </>
        ) : (
          action("Attach", open)
        )}
      </Stack>
      {overlay}
    </Box>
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

function usePickedSrc(file?: File) {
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

function isImage(file: File | undefined, contentType: string | undefined) {
  if (file) return Boolean(file.type?.startsWith("image/"));
  return Boolean(contentType?.startsWith("image/"));
}
