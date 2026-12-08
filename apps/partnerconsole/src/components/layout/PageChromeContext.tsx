import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useLocation } from "react-router-dom";

type PageChrome = {
  title?: string;
  sub?: string;
};

type PageChromeApi = {
  chrome: PageChrome | null;
  setChrome: (next: PageChrome | null) => void;
};

const PageChromeContext = createContext<PageChromeApi | null>(null);

export function PageChromeProvider({ children }: { children: ReactNode }) {
  const location = useLocation();
  const [chrome, setChrome] = useState<PageChrome | null>(null);

  useEffect(() => {
    setChrome(null);
  }, [location.pathname]);

  const value = useMemo(() => ({ chrome, setChrome }), [chrome]);
  return <PageChromeContext.Provider value={value}>{children}</PageChromeContext.Provider>;
}

export function usePageChrome(title?: string, sub?: string) {
  const api = useContext(PageChromeContext);
  useEffect(() => {
    if (!api) return;
    if (!title && !sub) {
      api.setChrome(null);
      return;
    }
    api.setChrome({ title, sub });
    return () => api.setChrome(null);
  }, [api, title, sub]);
}

export function usePageChromeState() {
  return useContext(PageChromeContext)?.chrome ?? null;
}
