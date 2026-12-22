import {
  createContext,
  useContext,
  useEffect,
  useRef,
  useState,
  type Dispatch,
  type ReactNode,
  type SetStateAction,
} from "react";

type PageChrome = {
  title?: string;
  sub?: string;
};

export type PageExport = {
  run: () => void | Promise<void>;
  disabled?: boolean;
};

const PageChromeContext = createContext<PageChrome | null>(null);
const SetPageChromeContext = createContext<((next: PageChrome | null) => void) | null>(null);
const PageExportContext = createContext<PageExport | null>(null);
const SetPageExportContext = createContext<((next: PageExport | null) => void) | null>(null);
const PageActionsHostContext = createContext<HTMLElement | null>(null);
const SetPageActionsHostContext = createContext<Dispatch<
  SetStateAction<HTMLElement | null>
> | null>(null);

export function PageChromeProvider({ children }: { children: ReactNode }) {
  const [chrome, setChrome] = useState<PageChrome | null>(null);
  const [pageExport, setPageExport] = useState<PageExport | null>(null);
  const [actionsHost, setActionsHost] = useState<HTMLElement | null>(null);
  return (
    <SetPageChromeContext.Provider value={setChrome}>
      <PageChromeContext.Provider value={chrome}>
        <SetPageExportContext.Provider value={setPageExport}>
          <PageExportContext.Provider value={pageExport}>
            <SetPageActionsHostContext.Provider value={setActionsHost}>
              <PageActionsHostContext.Provider value={actionsHost}>
                {children}
              </PageActionsHostContext.Provider>
            </SetPageActionsHostContext.Provider>
          </PageExportContext.Provider>
        </SetPageExportContext.Provider>
      </PageChromeContext.Provider>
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

export function usePageExport(spec: PageExport | null) {
  const setExport = useContext(SetPageExportContext);
  const runRef = useRef(spec?.run);
  runRef.current = spec?.run;
  const enabled = spec != null;
  const disabled = spec?.disabled ?? false;
  useEffect(() => {
    if (!setExport) return;
    if (!enabled) {
      setExport(null);
      return;
    }
    setExport({
      disabled,
      run: () => runRef.current?.(),
    });
    return () => setExport(null);
  }, [setExport, enabled, disabled]);
}

export function usePageExportState() {
  return useContext(PageExportContext);
}

export function usePageActionsHost() {
  return useContext(PageActionsHostContext);
}

export function useSetPageActionsHost() {
  return useContext(SetPageActionsHostContext);
}
