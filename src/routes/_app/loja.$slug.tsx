import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { Loader2, MapPin, ShieldCheck, Star, Store as StoreIcon, Share2, Mail, Phone } from "lucide-react";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";

export const Route = createFileRoute("/_app/loja/$slug")({
  loader: async ({ params: { slug } }) => {
    try {
      const { data } = await (supabase as any)
        .from("stores")
        .select("name,description,logo_url,banner_url,rating_avg,rating_count")
        .eq("slug", slug)
        .eq("is_active", true)
        .maybeSingle();
      return { seo: data ?? null };
    } catch {
      return { seo: null };
    }
  },
  head: ({ params, loaderData }) => {
    const s: any = (loaderData as any)?.seo;
    const url = `https://afilishop.lovable.app/loja/${params.slug}`;
    const name = s?.name || params.slug;
    const title = `${name} — Loja na AfiliShop`;
    const desc = s?.description
      ? String(s.description).replace(/\s+/g, " ").slice(0, 155)
      : `Conheça a loja ${name} na AfiliShop: produtos, ofertas e avaliações de compradores.`;
    const image = s?.banner_url || s?.logo_url || null;
    const meta: any[] = [
      { title },
      { name: "description", content: desc },
      { property: "og:title", content: title },
      { property: "og:description", content: desc },
      { property: "og:type", content: "website" },
      { property: "og:url", content: url },
      { name: "twitter:title", content: title },
      { name: "twitter:description", content: desc },
    ];
    if (image) {
      meta.push({ property: "og:image", content: image });
      meta.push({ name: "twitter:image", content: image });
    }
    const ld: any = {
      "@context": "https://schema.org",
      "@type": "Store",
      name,
      description: desc,
      url,
      image: image || undefined,
    };
    if (s?.rating_count > 0) {
      ld.aggregateRating = {
        "@type": "AggregateRating",
        ratingValue: Number(s.rating_avg),
        reviewCount: Number(s.rating_count),
      };
    }
    return {
      meta,
      links: [{ rel: "canonical", href: url }],
      scripts: [{ type: "application/ld+json", children: JSON.stringify(ld) }],
    };
  },
  component: StorePage,
});


type Store = {
  id: string;
  owner_id: string;
  name: string;
  slug: string;
  logo_url: string | null;
  banner_url: string | null;
  description: string | null;
  policy: string | null;
  contact_email?: string | null;
  contact_phone?: string | null;
  rating_avg: number;
  rating_count: number;
  is_verified: boolean;
  is_active: boolean;
};

type OwnerProfile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  city: string | null;
  state: string | null;
};

function StorePage() {
  const { slug } = Route.useParams();
  const [store, setStore] = useState<Store | null>(null);
  const [owner, setOwner] = useState<OwnerProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [followers, setFollowers] = useState(0);
  const [videos, setVideos] = useState(0);

  useEffect(() => {
    void (async () => {
      setLoading(true);
      // Contact fields are private: only the store owner or an admin can read
      // them, through the security-definer RPC below.
      const publicCols =
        "id,owner_id,name,slug,logo_url,banner_url,description,policy,rating_avg,rating_count,is_verified,is_active";
      const { data: s } = await (supabase as any)
        .from("stores")
        .select(publicCols)
        .eq("slug", slug)
        .eq("is_active", true)
        .maybeSingle();
      if (!s) {
        setLoading(false);
        return;
      }
      const { data: contact } = await (supabase as any).rpc("get_store_contact", {
        _store_id: s.id,
      });
      const c = Array.isArray(contact) ? contact[0] : contact;
      setStore({
        ...(s as Store),
        contact_email: c?.contact_email ?? null,
        contact_phone: c?.contact_phone ?? null,
      });




      const [{ data: p }, { count: fc }, { count: vc }] = await Promise.all([
        supabase
          .from("profiles")
          .select("id,display_name,avatar_url,city,state")
          .eq("id", s.owner_id)
          .maybeSingle(),
        supabase
          .from("user_follows")
          .select("*", { count: "exact", head: true })
          .eq("following_id", s.owner_id),
        supabase
          .from("social_videos")
          .select("*", { count: "exact", head: true })
          .eq("user_id", s.owner_id)
          .eq("is_active", true),
      ]);
      setOwner(p as OwnerProfile);
      setFollowers(fc ?? 0);
      setVideos(vc ?? 0);
      setLoading(false);
    })();
  }, [slug]);

  if (loading) {
    return (
      <div className="flex justify-center py-24">
        <Loader2 className="h-8 w-8 animate-spin text-orange-500" />
      </div>
    );
  }

  if (!store) {
    return (
      <div className="max-w-md mx-auto text-center py-24 space-y-3">
        <StoreIcon className="h-12 w-12 mx-auto text-muted-foreground" />
        <h1 className="text-xl font-bold">Loja não encontrada</h1>
        <Link to="/" className="text-orange-500 underline text-sm">
          Voltar ao início
        </Link>
      </div>
    );
  }

  const share = async () => {
    const url = typeof window !== "undefined" ? window.location.href : "";
    try {
      if (navigator.share) await navigator.share({ title: store.name, url });
      else {
        await navigator.clipboard.writeText(url);
        toast.success("Link copiado");
      }
    } catch {}
  };

  return (
    <div className="max-w-3xl mx-auto pb-24">
      <div className="relative h-40 md:h-56 bg-gradient-to-br from-orange-400 to-pink-500 overflow-hidden">
        {store.banner_url && (
          <img
            src={store.banner_url}
            alt=""
            className="h-full w-full object-cover"
          />
        )}
      </div>

      <div className="px-4">
        <div className="flex items-end gap-4 -mt-10">
          <div className="h-20 w-20 rounded-2xl ring-4 ring-background bg-muted overflow-hidden shrink-0">
            {store.logo_url ? (
              <img src={store.logo_url} className="h-full w-full object-cover" />
            ) : (
              <div className="h-full w-full flex items-center justify-center bg-orange-100 dark:bg-orange-900/30">
                <StoreIcon className="h-8 w-8 text-orange-600" />
              </div>
            )}
          </div>
          <div className="flex-1 min-w-0 pb-2">
            <div className="flex items-center gap-1.5">
              <h1 className="text-xl font-black truncate">{store.name}</h1>
              {store.is_verified && (
                <ShieldCheck className="h-5 w-5 text-blue-500 shrink-0" />
              )}
            </div>
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground mt-1">
              {store.rating_count > 0 && (
                <span className="flex items-center gap-1">
                  <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
                  {store.rating_avg.toFixed(1)} ({store.rating_count})
                </span>
              )}
              {owner && (owner.city || owner.state) && (
                <span className="flex items-center gap-1">
                  <MapPin className="h-3.5 w-3.5" />
                  {[owner.city, owner.state].filter(Boolean).join(", ")}
                </span>
              )}
            </div>
          </div>
        </div>

        <div className="flex gap-4 py-4 text-center">
          <Stat label="Seguidores" value={followers} />
          <Stat label="Vídeos" value={videos} />
          <Stat label="Avaliações" value={store.rating_count} />
        </div>

        <div className="flex gap-2">
          {owner && (
            <Link
              to="/perfil/$userId"
              params={{ userId: store.owner_id }}
              className="flex-1"
            >
              <Button
                variant="outline"
                className="w-full rounded-full font-semibold"
              >
                Ver perfil
              </Button>
            </Link>
          )}
          <Button
            variant="outline"
            size="icon"
            className="rounded-full"
            onClick={share}
            aria-label="Compartilhar loja"
          >
            <Share2 className="h-4 w-4" />
          </Button>
        </div>

        {store.description && (
          <section className="mt-5 space-y-1.5">
            <h2 className="font-bold text-sm text-muted-foreground uppercase tracking-wide">
              Sobre a loja
            </h2>
            <p className="text-sm whitespace-pre-wrap">{store.description}</p>
          </section>
        )}

        {(store.contact_email || store.contact_phone) && (
          <section className="mt-5 space-y-1.5">
            <h2 className="font-bold text-sm text-muted-foreground uppercase tracking-wide">
              Contato
            </h2>
            <div className="space-y-1 text-sm">
              {store.contact_email && (
                <a
                  href={`mailto:${store.contact_email}`}
                  className="flex items-center gap-2 text-orange-600"
                >
                  <Mail className="h-4 w-4" />
                  {store.contact_email}
                </a>
              )}
              {store.contact_phone && (
                <a
                  href={`tel:${store.contact_phone}`}
                  className="flex items-center gap-2 text-orange-600"
                >
                  <Phone className="h-4 w-4" />
                  {store.contact_phone}
                </a>
              )}
            </div>
          </section>
        )}

        {store.policy && (
          <section className="mt-5 space-y-1.5">
            <h2 className="font-bold text-sm text-muted-foreground uppercase tracking-wide">
              Política da loja
            </h2>
            <p className="text-sm whitespace-pre-wrap text-muted-foreground">
              {store.policy}
            </p>
          </section>
        )}
      </div>
    </div>
  );
}

function Stat({ label, value }: { label: string; value: number }) {
  return (
    <div className="flex-1">
      <p className="text-lg font-black">{value}</p>
      <p className="text-xs text-muted-foreground">{label}</p>
    </div>
  );
}
