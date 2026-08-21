import type { CSSProperties, ReactNode } from "react";
import { cn } from "@/lib/utils";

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
 * - Usuários comuns mantêm o avatar circular normal.
 * - A moldura real é exclusiva da identidade oficial Afilishopp.
 * - A identificação visual não depende do objeto parcial de perfil carregar
 *   `is_admin`, evitando desaparecer em telas como /conta.
 * - Permissões administrativas continuam sendo decididas fora deste componente.
 * - A moldura troca automaticamente com a classe global `dark`.
 * - As imagens da moldura são backgrounds absolutos: se um asset falhar,
 *   ele nunca cria uma caixa de imagem quebrada nem altera o layout.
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

  const frameStyle = (src: string): CSSProperties => ({
    position: "absolute",
    left: "50%",
    top: "50%",
    width: "168%",
    height: "168%",
    transform: "translate(-50%, -50%)",
    backgroundImage: `url(${src})`,
    backgroundRepeat: "no-repeat",
    backgroundPosition: "center",
    backgroundSize: "contain",
  });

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
      {hasRoyalFrame ? (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -inset-[5%] z-[-1] rounded-full ring-2 ring-amber-400/45 dark:ring-sky-400/40"
        />
      ) : null}

      <div className="relative z-0 flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-muted ring-1 ring-border/70">
        {avatarUrl ? (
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
          <span className="text-[0.72em] font-black text-muted-foreground">{initial}</span>
        )}
      </div>

      {hasRoyalFrame ? (
        <>
          <span
            aria-hidden="true"
            className="pointer-events-none absolute z-10 block select-none dark:hidden"
            style={frameStyle("/frames/admin-frame-light.webp?v=4")}
          />
          <span
            aria-hidden="true"
            className="pointer-events-none absolute z-10 hidden select-none dark:block"
            style={frameStyle("/frames/admin-frame-dark.webp?v=4")}
          />
        </>
      ) : null}
    </div>
  );
}
