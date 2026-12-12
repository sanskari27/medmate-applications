import { Button } from "@medmate/ui";

export function Back({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="link"
      className="mt-3.5 block w-full text-center text-[13px]"
      onClick={onClick}
    >
      ← Back
    </Button>
  );
}
