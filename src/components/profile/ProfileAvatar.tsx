import { useEffect, useState, type CSSProperties, type ReactNode } from "react";
import { cn } from "@/lib/utils";
import {
  ADMIN_FRAME_DARK,
  ADMIN_FRAME_LIGHT,
} from "@/components/profile/adminFrameData";
import {
  readThemePreference,
  resolveTheme,
  THEME_CHANGE_EVENT,
} from "@/lib/theme";

type ProfileAvatarProps = {
  avatarUrl?: string | null;
  displayName?: string | null;
  isAdmin?: boolean | null;
  className?: string;
  imageClassName?: string;
  fallback?: ReactNode;
  alt?: string;
  style?: CSSProperties;
};

type ResolvedTheme = "light" | "dark";

function getResolvedTheme(): ResolvedTheme {
  if (typeof window === "undefined") return "light";
  return resolveTheme(readThemePreference());
}

export function ProfileAvatar({
  avatarUrl,
  displayName,
  className,
  imageClassName,
  fallback,
  alt,
  style,
}: ProfileAvatarProps) {
  const normalizedName = (displayName || "").trim().toLowerCase();
  const initial = (displayName || "U").trim().slice(0, 1).toUpperCase() || "U";
  const hasRoyalFrame = normalizedName === "afilishopp";
  const [resolvedTheme, setResolvedTheme] = useState<ResolvedTheme>("light");

  useEffect(() => {
    if (!hasRoyalFrame || typeof window === "undefined") return;

    const syncTheme = () => setResolvedTheme(getResolvedTheme());
    const handleThemeChange = (event: Event) => {
      const resolved = (event as CustomEvent<{ resolved?: ResolvedTheme }>).detail
        ?.resolved;
      setResolvedTheme(
        resolved === "dark"
          ? "dark"
          : resolved === "light"
            ? "light"
            : getResolvedTheme(),
      );
    };

    syncTheme();
    window.addEventListener(THEME_CHANGE_EVENT, handleThemeChange);

    const media = window.matchMedia("(prefers-color-scheme: dark)");
    const handleSystemTheme = () => {
      if (readThemePreference() === "system") syncTheme();
    };
    media.addEventListener?.("change", handleSystemTheme);

    const observer = new MutationObserver(syncTheme);
    observer.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["class", "data-theme-preference"],
    });

    return () => {
      window.removeEventListener(THEME_CHANGE_EVENT, handleThemeChange);
      media.removeEventListener?.("change", handleSystemTheme);
      observer.disconnect();
    };
  }, [hasRoyalFrame]);

  const frameStyle: CSSProperties = {
    position: "absolute",
    left: "50%",
    top: "50%",
    width: "178%",
    height: "178%",
    maxWidth: "none",
    maxHeight: "none",
    minWidth: 0,
    transform: "translate(-50%, -50%)",
    objectFit: "contain",
    pointerEvents: "none",
    userSelect: "none",
    zIndex: 20,
    filter:
      resolvedTheme === "dark"
        ? "contrast(1.14) saturate(1.18) brightness(1.08) drop-shadow(0 3px 7px rgba(0,0,0,.42))"
        : "contrast(1.1) saturate(1.12) drop-shadow(0 3px 6px rgba(31,41,55,.22))",
  };

  const frameSrc =
    resolvedTheme === "dark" ? ADMIN_FRAME_DARK : ADMIN_FRAME_LIGHT;

  return (
    <div
      className={cn(
        "relative shrink-0 overflow-visible rounded-full",
        hasRoyalFrame && "z-[1]",
        className,
      )}
      style={style}
      data-admin-frame={hasRoyalFrame ? "true" : undefined}
      data-frame-theme={hasRoyalFrame ? resolvedTheme : undefined}
    >
      <div className="relative z-0 flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted ring-1 ring-border/70">
        {avatarUrl ? (
          <img
            src={avatarUrl}
            alt={alt || displayName || "Foto do perfil"}
            loading="lazy"
            decoding="async"
            className={cn("block rounded-full object-cover", imageClassName)}
            style={{ width: "100%", height: "100%", maxWidth: "100%" }}
          />
        ) : fallback ? (
          fallback
        ) : (
          <span className="text-[0.72em] font-black text-muted-foreground">{initial}</span>
        )}
      </div>

      {hasRoyalFrame ? (
        <img
          key={resolvedTheme}
          src={frameSrc}
          alt=""
          aria-hidden="true"
          draggable={false}
          className="absolute block"
          style={frameStyle}
        />
      ) : null}
    </div>
  );
}
