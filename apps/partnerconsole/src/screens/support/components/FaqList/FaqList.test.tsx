import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { FaqList } from "./FaqList";

const faq = {
  id: "f1",
  question: "How do I reset a PIN?",
  answer: "Use the forgot PIN link.",
  position: 1,
  published: true,
};

describe("FaqList", () => {
  it("opens an answer and shows an empty list", () => {
    const onToggle = vi.fn();
    const view = render(<FaqList items={[faq]} openId={null} onToggle={onToggle} />);
    expect(screen.queryByText(faq.answer)).toBeNull();
    fireEvent.click(screen.getByText(faq.question));
    expect(onToggle).toHaveBeenCalledWith("f1");
    view.rerender(<FaqList items={[faq]} openId="f1" onToggle={onToggle} />);
    expect(screen.getByText(faq.answer)).toBeTruthy();
    view.rerender(<FaqList items={[]} openId={null} onToggle={onToggle} />);
    expect(screen.getByText("No FAQs yet.")).toBeTruthy();
  });
});
