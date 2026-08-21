import type { CSSProperties, ReactNode } from "react";
import { cn } from "@/lib/utils";
import {
  ADMIN_FRAME_DARK,
  ADMIN_FRAME_LIGHT,
} from "@/components/profile/adminFrameData";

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

/**
 * Avatar social reutilizável da AfiliShop.
 *
 * A moldura da identidade oficial Afilishopp é uma decoração absoluta,
 * independente do fluxo da página. Os assets ficam embutidos no bundle para
 * não depender de /public, CDN ou cache do preview.
 */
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

  const frameStyle: CSSProperties = {
    position: "absolute",
    left: "50%",
    top: "50%",
    width: "168%",
    height: "168%",
    maxWidth: "none",
    transform: "translate(-50%, -50%)",
    objectFit: "contain",
    pointerEvents: "none",
    userSelect: "none",
  };

  return (
    <div
      className={cn(
        "relative shrink-0 overflow-visible rounded-full",
        hasRoyalFrame && "z-[1]",
        className,
      )}
      style={style}
      data-admin-frame={hasRoyalFrame ? "true" : undefined}
    >
      <div className="relative z-0 flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted ring-1 ring-border/70">
        {avatarUrl ? (
          <img
            src={avatarUrl}
            alt={alt || displayName || "Foto do perfil"}
            loading="lazy"
            decoding="async"
            className={cn("block h-full w-full rounded-full object-cover", imageClassName)}
            style={{ width: "100%", height: "100%", maxWidth: "100%" }}
          />
        ) : fallback ? (
          fallback
        ) : (
          <span className="text-[0.72em] font-black text-muted-foreground">{initial}</span>
        )}
      </div>

      {hasRoyalFrame ? (
        <>
          <img
            src={ADMIN_FRAME_LIGHT}
            alt=""
            aria-hidden="true"
            draggable={false}
            className="absolute z-20 block dark:hidden"
            style={frameStyle}
          />
          <img
            src={ADMIN_FRAME_DARK}
            alt=""
            aria-hidden="true"
            draggable={false}
            className="absolute z-20 hidden dark:block"
            style={frameStyle}
          />
        </>
      ) : null}
    </div>
  );
}
