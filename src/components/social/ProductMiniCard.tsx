import { ShoppingBag } from "lucide-react";

export function ProductMiniCard({
  image,
  title,
  price,
  url,
  productId,
}: {
  image?: string | null;
  title?: string | null;
  price?: number | null;
  url?: string | null;
  productId?: string | null;
}) {
  if (!title && !url && !productId) return null;
  const href = productId ? `/produto/${productId}` : url || "#";
  const isExternal = !productId && !!url;

  return (
    <a
      href={href}
      target={isExternal ? "_blank" : undefined}
      rel={isExternal ? "noopener noreferrer" : undefined}
      onClick={(e) => e.stopPropagation()}
      className="flex items-center gap-3 rounded-2xl bg-white/95 backdrop-blur p-2.5 shadow-xl border border-orange-100 hover:scale-[1.02] transition-transform"
    >
      <div className="h-12 w-12 shrink-0 overflow-hidden rounded-xl bg-orange-50 flex items-center justify-center">
        {image ? (
          <img src={image} alt={title || ""} className="h-full w-full object-cover" />
        ) : (
          <ShoppingBag className="h-6 w-6 text-orange-500" />
        )}
      </div>
      <div className="flex-1 min-w-0">
        <p className="text-xs font-semibold text-gray-900 truncate leading-tight">
          {title || "Produto"}
        </p>
        {price != null && (
          <p className="text-sm font-bold text-orange-600">
            R$ {Number(price).toFixed(2).replace(".", ",")}
          </p>
        )}
      </div>
      <span className="rounded-full bg-gradient-to-r from-orange-500 to-orange-600 px-3 py-1.5 text-xs font-bold text-white shadow-md">
        Ver
      </span>
    </a>
  );
}
