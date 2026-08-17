import { Moon, Sun } from "lucide-react";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import {
  applyThemePreference,
  readThemePreference,
  resolveTheme,
  saveThemePreference,
  THEME_CHANGE_EVENT,
  type ThemePreference,
} from "@/lib/theme";

type ResolvedTheme = Exclude<ThemePreference, "system">;

export function ThemeToggle() {
  const [preference, setPreference] = useState<ThemePreference>("system");
  const [resolved, setResolved] = useState<ResolvedTheme>("light");

  useEffect(() => {
    const media = window.matchMedia("(prefers-color-scheme: dark)");

    const sync = () => {
      const nextPreference = readThemePreference();
      setPreference(nextPreference);
      setResolved(applyThemePreference(nextPreference));
    };

    const handleThemeChange = (event: Event) => {
      const detail = (event as CustomEvent<{ preference?: ThemePreference }>)
        .detail;
      const nextPreference = detail?.preference ?? readThemePreference();
      setPreference(nextPreference);
      setResolved(applyThemePreference(nextPreference));
    };

    const handleSystemChange = () => {
      if (readThemePreference() !== "system") return;
      setResolved(resolveTheme("system"));
      applyThemePreference("system");
    };

    sync();
    window.addEventListener(THEME_CHANGE_EVENT, handleThemeChange);
    media.addEventListener("change", handleSystemChange);
    return () => {
      window.removeEventListener(THEME_CHANGE_EVENT, handleThemeChange);
      media.removeEventListener("change", handleSystemChange);
    };
  }, []);

  const toggle = () => {
    const next: ResolvedTheme = resolved === "light" ? "dark" : "light";
    setPreference(next);
    setResolved(saveThemePreference(next));
  };

  const label =
    preference === "system"
      ? `Tema do aparelho: ${resolved === "dark" ? "escuro" : "claro"}`
      : `Ativar tema ${resolved === "light" ? "escuro" : "claro"}`;

  return (
    <Button
      variant="ghost"
      size="icon"
      onClick={toggle}
      className="rounded-full"
      aria-label={label}
      title={label}
    >
      {resolved === "light" ? (
        <Moon className="h-5 w-5" />
      ) : (
        <Sun className="h-5 w-5" />
      )}
    </Button>
  );
}
