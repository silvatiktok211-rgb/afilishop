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

const OFFICIAL_ACCOUNT_NAME = "afilishopp";
const AVATAR_TO_FRAME_RATIO = 0.48;

function getResolvedTheme(): ResolvedTheme {
  if (typeof window === "undefined") return "light";
  return resolveTheme(readThemePreference());
}

export function ProfileAvatar({
  avatarUrl,
  displayName,
  isAdmin,
  className,
  imageClassName,
  fallback,
  alt,
  style,
}: ProfileAvatarProps) {
  const normalizedName = (displayName || "").trim().toLowerCase();
  const initial = (displayName || "U").trim().slice(0, 1).toUpperCase() || "U";
  const hasKwaiFrame = Boolean(isAdmin);
  const hasRoyalFrame = !hasKwaiFrame && normalizedName === OFFICIAL_ACCOUNT_NAME;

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

  const activeFrame =
    resolvedTheme === "dark" ? ADMIN_FRAME_DARK : ADMIN_FRAME_LIGHT;
  const avatarPercent = `${AVATAR_TO_FRAME_RATIO * 100}%`;

  const photo = avatarUrl ? (
    <img
      src={avatarUrl}
      alt={alt || displayName || "Foto do perfil"}
      loading="lazy"
      decoding="async"
      className={cn("block h-full w-full rounded-full object-cover", imageClassName)}
    />
  ) : fallback ? (
    fallback
  ) : (
    <span
      className={cn(
        "font-black text-muted-foreground",
        hasRoyalFrame ? "text-[0.5em]" : "text-[0.72em]",
      )}
    >
      {initial}
    </span>
  );

  if (hasKwaiFrame) {
    return (
      <div
        className={cn("relative shrink-0 overflow-visible rounded-full", className)}
        style={style}
        data-kwai-frame="true"
      >
        <div className="kwai-frame-halo pointer-events-none absolute -inset-[6%] rounded-full" />
        <div className="kwai-frame-ring absolute -inset-[5%] rounded-full" />
        <div className="absolute -inset-[5%] rounded-full [mask:radial-gradient(circle,transparent 62%,#000 63%)]" />
        <div className="absolute inset-0 rounded-full bg-background p-[3%]">
          <div className="relative flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted">
            {photo}
          </div>
        </div>
        <span className="absolute -bottom-[7%] left-1/2 z-20 -translate-x-1/2 rounded-full bg-primary px-[0.5em] py-[0.1em] text-[0.24em] font-black uppercase tracking-[0.14em] text-primary-foreground shadow-sm ring-1 ring-background">
          Admin
        </span>
      </div>
    );
  }

  if (!hasRoyalFrame) {

    return (
      <div
        className={cn("relative shrink-0 overflow-visible rounded-full", className)}
        style={style}
      >
        <div className="relative flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted ring-1 ring-border/70">
          {photo}
        </div>
      </div>
    );
  }

  return (
    <div
      className={cn("relative shrink-0 overflow-visible", className)}
      style={style}
      data-admin-frame="true"
      data-frame-theme={resolvedTheme}
    >
      <div
        className="absolute left-1/2 top-1/2 flex items-center justify-center overflow-hidden rounded-full bg-muted"
        style={{
          width: avatarPercent,
          height: avatarPercent,
          transform: "translate(-50%, -50%)",
        }}
      >
        {photo}
      </div>

      <img
        key={resolvedTheme}
        src={activeFrame}
        alt=""
        aria-hidden="true"
        draggable={false}
        className="pointer-events-none absolute inset-0 z-20 h-full w-full select-none object-contain"
      />
    </div>
  );
}
