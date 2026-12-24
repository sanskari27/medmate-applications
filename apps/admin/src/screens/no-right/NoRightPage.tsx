import { Link } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { RightHolders } from "@/components/molecules/RightHolders";
import { Page } from "@/components/organisms";
import type { Right } from "@/libs/types";

export function NoRightPage({ right }: { right: Right }) {
  return (
    <Page title="Your role cannot open this page">
      <div className="grid justify-items-center gap-3 rounded-md border border-line bg-paper px-6 py-14 text-center">
        <Text asChild className="max-w-[60ch] text-[13.5px] text-ink">
          <div>
            <RightHolders what="This page" right={right} />
          </div>
        </Text>
        <Button variant="link" asChild className="text-[13px]">
          <Link to="/role-guide">Open the role guide</Link>
        </Button>
      </div>
    </Page>
  );
}
