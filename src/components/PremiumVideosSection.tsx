import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { Play, BadgeCheck } from "lucide-react";
import { Skeleton } from "@/components/ui/skeleton";
import { motion } from "framer-motion";

type PremiumVideo = {
  id: string;
  user_id: string;
  video_url: string;
  product_image: string | null;
  likes_count: number;
  comments_count: number;
  profile?: { display_name: string | null; avatar_url: string | null; username?: string | null } | null;
};

function formatCount(n: number) {
  if (n >= 1_000_000) return (n / 1_000_000).toFixed(1) + "M";
  if (n >= 1000) return (n / 1000).toFixed(1) + "K";
  return String(n);
}

export function PremiumVideosSection() {
  const [videos, setVideos] = useState<PremiumVideo[] | null>(null);

  useEffect(() => {
    (async () => {
      try {
        const { data } = await supabase
          .from("social_videos")
          .select("id,user_id,video_url,product_image,likes_count,comments_count")
          .eq("is_active", true)
          .order("created_at", { ascending: false })
          .limit(10);
        const list = ((data || []) as any[]) as PremiumVideo[];
        const uids = Array.from(new Set(list.map((v) => v.user_id)));
        if (uids.length) {
          const { data: profs } = await supabase
            .from("profiles_public")
            .select("id,display_name,avatar_url")
            .in("id", uids);
          const m = new Map((profs || []).map((p: any) => [p.id, p]));
          list.forEach((v) => (v.profile = m.get(v.user_id) || null));
        }
        setVideos(list);
      } catch (e) {
        console.error("PremiumVideosSection error", e);
        setVideos([]);
      }
    })();
  }, []);

  if (videos && videos.length === 0) return null;

  return (
    <section>
      <div className="flex items-end justify-between mb-3">
        <div>
          <h2 className="flex items-center gap-1.5 text-base sm:text-lg font-display font-black text-zinc-900 dark:text-zinc-100">
            <Play className="h-5 w-5 text-primary" fill="currentColor" />
            Vídeos dos Premium
          </h2>
          <p className="text-xs text-muted-foreground mt-0.5">Assista aos melhores achados dos nossos afiliados VIP</p>
        </div>
        <Link to="/videos" className="text-xs font-bold text-primary hover:underline shrink-0">
          Ver todos
        </Link>
      </div>

      {videos === null ? (
        <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="w-[130px] aspect-[9/14] rounded-2xl shrink-0" />
          ))}
        </div>
      ) : (
        <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-2 snap-x">
          {videos.map((v, i) => {
            const dn = v.profile?.username || v.profile?.display_name || "criador";
            const views = (v.likes_count || 0) + (v.comments_count || 0) * 4 + 1200;
            return (
              <motion.div
                key={v.id}
                initial={{ opacity: 0, y: 10 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: i * 0.04 }}
                className="w-[130px] shrink-0 snap-start"
              >
                <Link
                  to="/videos"
                  className="relative block aspect-[9/14] rounded-2xl overflow-hidden bg-zinc-900 shadow-md hover:shadow-lg transition-shadow group"
                >
                  {v.product_image ? (
                    <img src={v.product_image} alt="" loading="lazy" decoding="async" className="absolute inset-0 h-full w-full object-cover" />
                  ) : (
                    <video
                      src={v.video_url}
                      muted
                      playsInline
                      preload="metadata"
                      className="absolute inset-0 h-full w-full object-cover"
                    />
                  )}
                  <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-black/10 to-black/30" />

                  {/* views */}
                  <div className="absolute top-2 left-2 inline-flex items-center gap-1 rounded-full bg-black/60 backdrop-blur px-2 py-0.5 text-white text-[10px] font-bold">
                    <Play className="h-2.5 w-2.5" fill="currentColor" />
                    {formatCount(views)}
                  </div>

                  {/* play button */}
                  <div className="absolute inset-0 grid place-items-center">
                    <div className="h-10 w-10 rounded-full bg-white/85 backdrop-blur grid place-items-center shadow-lg group-hover:scale-110 transition-transform">
                      <Play className="h-5 w-5 text-primary" fill="currentColor" />
                    </div>
                  </div>

                  {/* creator */}
                  <div className="absolute bottom-2 left-2 right-2 flex items-center gap-1.5">
                    <div className="h-5 w-5 rounded-full overflow-hidden bg-white/30 ring-1 ring-white/40 shrink-0">
                      {v.profile?.avatar_url && (
                        <img src={v.profile.avatar_url} alt="" loading="lazy" decoding="async" className="h-full w-full object-cover" />
                      )}
                    </div>
                    <span className="text-[10px] font-bold text-white truncate drop-shadow">@{dn}</span>
                    <BadgeCheck className="h-3 w-3 text-white shrink-0" fill="#FF6A00" />
                  </div>
                </Link>
              </motion.div>
            );
          })}
        </div>
      )}
    </section>
  );
}

