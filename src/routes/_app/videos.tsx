import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { VideoFeedItem, type SocialVideo } from "@/components/social/VideoFeedItem";
import { CommentsSheet } from "@/components/social/CommentsSheet";
import { Loader2, Film } from "lucide-react";

export const Route = createFileRoute("/_app/videos")({
  component: VideosFeed,
});

function VideosFeed() {
  const [videos, setVideos] = useState<SocialVideo[]>([]);
  const [loading, setLoading] = useState(true);
  const [activeIdx, setActiveIdx] = useState(0);
  const [commentsFor, setCommentsFor] = useState<string | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const itemRefs = useRef<(HTMLDivElement | null)[]>([]);

  useEffect(() => {
    (async () => {
      const { data } = await supabase
        .from("social_videos")
        .select("*")
        .eq("is_active", true)
        .order("created_at", { ascending: false })
        .limit(30);
      const list = (data || []) as SocialVideo[];
      const userIds = Array.from(new Set(list.map((v) => v.user_id)));
      if (userIds.length) {
        const { data: profs } = await supabase
          .from("profiles")
          .select("id,display_name,avatar_url")
          .in("id", userIds);
        const map = new Map((profs || []).map((p: any) => [p.id, p]));
        list.forEach((v) => (v.profile = map.get(v.user_id) || null));
      }
      setVideos(list);
      setLoading(false);
    })();
  }, []);

  useEffect(() => {
    if (!containerRef.current) return;
    const obs = new IntersectionObserver(
      (entries) => {
        entries.forEach((e) => {
          if (e.isIntersecting && e.intersectionRatio > 0.6) {
            const idx = Number((e.target as HTMLElement).dataset.idx);
            setActiveIdx(idx);
          }
        });
      },
      { threshold: [0.6], root: containerRef.current },
    );
    itemRefs.current.forEach((el) => el && obs.observe(el));
    return () => obs.disconnect();
  }, [videos]);

  if (loading) {
    return (
      <div className="h-[calc(100vh-4rem)] flex items-center justify-center bg-black text-white">
        <Loader2 className="h-8 w-8 animate-spin" />
      </div>
    );
  }

  if (videos.length === 0) {
    return (
      <div className="h-[calc(100vh-4rem)] flex flex-col items-center justify-center bg-black text-white gap-4">
        <Film className="h-16 w-16 text-orange-500" />
        <h2 className="text-xl font-bold">Nenhum vídeo ainda</h2>
        <p className="text-sm text-white/60">Seja o primeiro a postar!</p>
      </div>
    );
  }

  return (
    <>
      <div
        ref={containerRef}
        className="h-[calc(100vh-4rem)] md:h-[calc(100vh-4rem)] overflow-y-auto snap-y snap-mandatory bg-black -mx-0"
        style={{ scrollSnapType: "y mandatory" }}
      >
        {videos.map((v, i) => (
          <div
            key={v.id}
            data-idx={i}
            ref={(el) => {
              itemRefs.current[i] = el;
            }}
            className="h-full w-full snap-start"
            style={{ height: "calc(100vh - 4rem)" }}
          >
            <VideoFeedItem
              video={v}
              isActive={i === activeIdx}
              onOpenComments={setCommentsFor}
              onDeleted={(id) => setVideos((prev) => prev.filter((x) => x.id !== id))}
            />
          </div>
        ))}
      </div>
      <CommentsSheet
        videoId={commentsFor}
        open={!!commentsFor}
        onOpenChange={(o) => !o && setCommentsFor(null)}
      />
    </>
  );
}
