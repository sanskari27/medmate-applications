import { Text } from "@medmate/ui";
import { Section } from "@/components/molecules/Section";
import type { OwnerDetail } from "@/libs/types/pharmacy";
import { codedReason } from "@/libs/utils/codeLabel";
import { decisionName, formatWhen, stageName, textValue } from "@/libs/utils/pharmacy/ownerModel";

export function History({ detail }: { detail: OwnerDetail }) {
  const reviews = detail.reviews ?? [];
  const blocks = detail.blockHistory ?? [];
  return (
    <>
      <Section title="Review history">
        {reviews.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No review decisions.</Text>
        ) : (
          <ul className="grid gap-3">
            {reviews.map((review) => (
              <li key={`${review.at}-${review.stage}`}>
                <Text className="text-[13.5px] font-bold">
                  {stageName(review.stage)} · {decisionName(review.decision)}
                </Text>
                <Text className="text-[13.5px] text-muted">
                  {textValue(review.actor)} ·{" "}
                  <time dateTime={review.at}>{formatWhen(review.at)}</time>
                </Text>
                {review.comment ? <Text className="text-[13.5px]">{review.comment}</Text> : null}
              </li>
            ))}
          </ul>
        )}
      </Section>
      <Section title="Block history">
        {blocks.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No closed block requests.</Text>
        ) : (
          <ul className="grid gap-3">
            {blocks.map((block) => (
              <li key={block.requestedAt}>
                <Text className="text-[13.5px] font-bold">
                  {decisionName(block.status)} · {codedReason(block)}
                </Text>
                <Text className="text-[13.5px] text-muted">
                  Requested by {textValue(block.requestedBy)} ·{" "}
                  <time dateTime={block.requestedAt}>{formatWhen(block.requestedAt)}</time>
                </Text>
                <Text className="text-[13.5px] text-muted">
                  Decided by {textValue(block.decidedBy)}
                  {block.decidedAt ? (
                    <>
                      {" "}
                      · <time dateTime={block.decidedAt}>{formatWhen(block.decidedAt)}</time>
                    </>
                  ) : null}
                </Text>
              </li>
            ))}
          </ul>
        )}
      </Section>
    </>
  );
}
