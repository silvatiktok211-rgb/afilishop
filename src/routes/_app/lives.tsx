import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Loader2, Radio, Users, ArrowLeft, Sparkles } from "lucide-react";

export const Route = createFileRoute("/_app/lives")({
  component: LivesPage,
});

const MIN_FOLLOWERS = 500;

function LivesPage() {
  const { user } = useAuth();
  const [followers, setFollowers] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!user) {
      setLoading(false);
      return;
    }
    (async () => {
      const { count } = await supabase
        .from("user_follows")
        .select("*", { count: "exact", head: true })
        .eq("following_id", user.id);
      setFollowers(count || 0);
      setLoading(false);
    })();
  }, [user]);

  const eligible = (followers ?? 0) >= MIN_FOLLOWERS;

  return (
    <div className="min-h-[80vh] bg-gradient-to-b from-black via-zinc-900 to-black text-white">
      <div className="max-w-2xl mx-auto px-4 pt-4 pb-24">
        <div className="flex items-center gap-3 mb-6">
          <Link
            to="/videos"
            className="h-9 w-9 rounded-full bg-white/10 backdrop-blur flex items-center justify-center"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div className="flex items-center gap-2">
            <span className="relative inline-flex h-2.5 w-2.5">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-amber-400 opacity-75"></span>
              <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-amber-400"></span>
            </span>
            <h1 className="text-xl font-black tracking-tight">Lives</h1>
          </div>
        </div>

        <div className="rounded-3xl border border-amber-400/30 bg-gradient-to-br from-amber-500/10 via-orange-500/5 to-transparent p-6 mb-6 text-center">
          <div className="mx-auto h-16 w-16 rounded-2xl bg-gradient-to-br from-amber-400 to-orange-500 flex items-center justify-center shadow-2xl shadow-amber-500/40 mb-4">
            <Radio className="h-8 w-8 text-white" />
          </div>
          <h2 className="text-2xl font-black mb-1">Em breve: Lives ao vivo</h2>
          <p className="text-sm text-white/70 max-w-md mx-auto">
            Transmissões em tempo real com seu público. Estamos finalizando a integração de
            streaming.
          </p>
        </div>

        {!user ? (
          <Link
            to="/login"
            className="block w-full text-center rounded-full bg-gradient-to-r from-amber-500 to-orange-600 py-3 font-bold"
          >
            Entrar para participar
          </Link>
        ) : loading ? (
          <div className="py-10 flex justify-center">
            <Loader2 className="h-6 w-6 animate-spin text-amber-400" />
          </div>
        ) : eligible ? (
          <div className="rounded-2xl border border-emerald-400/30 bg-emerald-500/10 p-4 flex items-center gap-3">
            <Sparkles className="h-6 w-6 text-emerald-400 shrink-0" />
            <div>
              <p className="font-bold text-emerald-300">Você está habilitado!</p>
              <p className="text-xs text-white/70">
                Assim que liberarmos as transmissões, você poderá iniciar sua live.
              </p>
            </div>
          </div>
        ) : (
          <div className="rounded-2xl border border-white/15 bg-white/5 p-5">
            <div className="flex items-center gap-3 mb-3">
              <Users className="h-6 w-6 text-amber-400" />
              <p className="font-bold">
                Você ainda não está capacitado para fazer lives.
              </p>
            </div>
            <p className="text-sm text-white/70 mb-4">
              Alcance a meta de {MIN_FOLLOWERS} seguidores e venha fazer parte das nossas lives!
            </p>
            <div className="w-full h-2 rounded-full bg-white/10 overflow-hidden mb-2">
              <div
                className="h-full bg-gradient-to-r from-amber-400 to-orange-500"
                style={{
                  width: `${Math.min(100, ((followers ?? 0) / MIN_FOLLOWERS) * 100)}%`,
                }}
              />
            </div>
            <p className="text-xs text-white/60">
              {followers ?? 0} / {MIN_FOLLOWERS} seguidores
            </p>
          </div>
        )}

        <div className="mt-8">
          <h3 className="text-sm font-bold text-white/70 uppercase tracking-wider mb-3">
            Lives no ar
          </h3>
          <div className="rounded-2xl border border-dashed border-white/15 p-8 text-center text-sm text-white/50">
            Nenhuma live no ar agora.
          </div>
        </div>
      </div>
    </div>
  );
}
