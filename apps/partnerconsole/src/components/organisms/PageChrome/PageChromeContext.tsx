import { createContext, useContext, useEffect, useState, type ReactNode } from "react";

type PageChrome = {
  title?: string;
  sub?: string;
};

const PageChromeContext = createContext<PageChrome | null>(null);
const SetPageChromeContext = createContext<((next: PageChrome | null) => void) | null>(null);

export function PageChromeProvider({ children }: { children: ReactNode }) {
  const [chrome, setChrome] = useState<PageChrome | null>(null);
  return (
    <SetPageChromeContext.Provider value={setChrome}>
      <PageChromeContext.Provider value={chrome}>{children}</PageChromeContext.Provider>
    </SetPageChromeContext.Provider>
  );
}

export function usePageChrome(title?: string, sub?: string) {
  const setChrome = useContext(SetPageChromeContext);
  useEffect(() => {
    if (!setChrome) return;
    if (!title && !sub) {
      setChrome(null);
      return;
    }
    setChrome({ title, sub });
    return () => setChrome(null);
  }, [setChrome, title, sub]);
}

export function usePageChromeState() {
  return useContext(PageChromeContext);
}
