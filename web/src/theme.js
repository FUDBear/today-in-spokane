import { useEffect, useState } from "react";

// Light / dark mode. The reader's choice ("system", "light" or "dark") is kept with their other
// settings (prefs.theme); "system" follows the device. The page sets data-theme="light"|"dark" on
// <html>, and styles.css switches its colors on that. index.html applies the saved choice before
// the page draws, so a dark page never flashes white.
export const THEMES = [["system", "System"], ["light", "Light"], ["dark", "Dark"]];
const PAPER = { light: "#F6F4F0", dark: "#151412" };   // the browser bar color (meta theme-color)
const darkQuery = () => (typeof matchMedia === "function" ? matchMedia("(prefers-color-scheme: dark)") : null);

export const resolveTheme = (choice) => (choice === "light" || choice === "dark" ? choice : darkQuery()?.matches ? "dark" : "light");

function apply(theme) {
  document.documentElement.dataset.theme = theme;
  document.querySelector('meta[name="theme-color"]')?.setAttribute("content", PAPER[theme]);
}

/** Applies the choice (and follows the device while it is "system"); returns "light" or "dark". */
export function useTheme(choice) {
  const [theme, setTheme] = useState(() => resolveTheme(choice));
  useEffect(() => {
    const update = () => { const t = resolveTheme(choice); apply(t); setTheme(t); };
    update();
    const query = choice === "light" || choice === "dark" ? null : darkQuery();
    query?.addEventListener?.("change", update);
    return () => query?.removeEventListener?.("change", update);
  }, [choice]);
  return theme;
}
