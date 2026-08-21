import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

type ProfileAvatarProps = {
  avatarUrl?: string | null;
  displayName?: string | null;
  isAdmin?: boolean | null;
  className?: string;
  imageClassName?: string;
  fallback?: ReactNode;
  alt?: string;
};

/**
 * Avatar social reutilizável da AfiliShop.
 *
 * - Usuários comuns mantêm o avatar circular normal.
 * - A moldura real é exclusiva do perfil oficial Afilishopp.
 * - A moldura troca automaticamente com a classe global `dark`.
 *
 * A moldura cresce para fora do avatar, então a foto continua legível em
 * perfil, comentários, notificações e conversas sem alterar o layout da linha.
 */
export function ProfileAvatar({
  avatarUrl,
  displayName,
  isAdmin = false,
  className,
  imageClassName,
  fallback,
  alt,
}: ProfileAvatarProps) {
  const initial = (displayName || "U").trim().slice(0, 1).toUpperCase() || "U";
  const hasRoyalFrame =
    Boolean(isAdmin) &&
    (displayName || "").trim().toLowerCase() === "afilishopp";

  return (
    <div
      className={cn(
        "relative shrink-0 overflow-visible rounded-full",
        hasRoyalFrame && "z-[1]",
        className,
      )}
      data-admin-frame={hasRoyalFrame ? "true" : undefined}
    >
      <div className="relative z-0 flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted ring-1 ring-border/70">
        {avatarUrl ? (
          <img
            src={avatarUrl}
            alt={alt || displayName || "Foto do perfil"}
            loading="lazy"
            decoding="async"
            className={cn("h-full w-full object-cover", imageClassName)}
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
            src="/frames/admin-frame-light.webp"
            alt=""
            aria-hidden="true"
            draggable={false}
            className="pointer-events-none absolute left-1/2 top-1/2 z-10 h-[168%] w-[168%] max-w-none -translate-x-1/2 -translate-y-1/2 select-none object-contain dark:hidden"
          />
          <img
            src="/frames/admin-frame-dark.webp"
            alt=""
            aria-hidden="true"
            draggable={false}
            className="pointer-events-none absolute left-1/2 top-1/2 z-10 hidden h-[168%] w-[168%] max-w-none -translate-x-1/2 -translate-y-1/2 select-none object-contain dark:block"
          />
        </>
      ) : null}
    </div>
  );
}
