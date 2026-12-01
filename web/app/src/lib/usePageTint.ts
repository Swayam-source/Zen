import { useEffect } from "react";
export function usePageTint(_color: unknown) {
  useEffect(() => {
    for (const el of document.querySelectorAll<HTMLElement>("[data-tint]")) {
      delete el.dataset.tint;
      el.style.removeProperty("--page-tint");
    }
    document.documentElement.style.removeProperty("--page-tint");
    delete document.documentElement.dataset.tint;
  }, []);
}
