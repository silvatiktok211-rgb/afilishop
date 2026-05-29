import { useEffect, useState } from "react";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Send, Trash2 } from "lucide-react";
import { toast } from "sonner";

type Comment = {
  id: string;
  user_id: string;
  content: string;
  created_at: string;
  profile?: { display_name: string | null; avatar_url: string | null } | null;
};

export function CommentsSheet({
  videoId,
  open,
  onOpenChange,
}: {
  videoId: string | null;
  open: boolean;
  onOpenChange: (o: boolean) => void;
}) {
  const { user, isAdmin } = useAuth();
  const [items, setItems] = useState<Comment[]>([]);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);

  const load = async () => {
    if (!videoId) return;
    const { data } = await supabase
      .from("video_comments")
      .select("*")
      .eq("video_id", videoId)
      .order("created_at", { ascending: false })
      .limit(100);
    const list = (data || []) as Comment[];
    const ids = Array.from(new Set(list.map((c) => c.user_id)));
    if (ids.length) {
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .in("id", ids);
      const map = new Map((profs || []).map((p: any) => [p.id, p]));
      list.forEach((c) => (c.profile = map.get(c.user_id) || null));
    }
    setItems(list);
  };

  useEffect(() => {
    if (open) load();
  }, [open, videoId]);

  const send = async () => {
    if (!user) return toast.error("Faça login");
    if (!text.trim() || !videoId) return;
    setBusy(true);
    const { error } = await supabase
      .from("video_comments")
      .insert({ video_id: videoId, user_id: user.id, content: text.trim() });
    setBusy(false);
    if (error) return toast.error(error.message);
    setText("");
    load();
  };

  const del = async (id: string) => {
    await supabase.from("video_comments").delete().eq("id", id);
    load();
  };

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="bottom" className="h-[75vh] rounded-t-3xl flex flex-col">
        <SheetHeader>
          <SheetTitle>Comentários</SheetTitle>
        </SheetHeader>
        <div className="flex-1 overflow-y-auto -mx-6 px-6 py-2 space-y-3">
          {items.length === 0 && (
            <p className="text-center text-sm text-muted-foreground py-12">
              Seja o primeiro a comentar
            </p>
          )}
          {items.map((c) => (
            <div key={c.id} className="flex gap-3 items-start">
              <div className="h-9 w-9 rounded-full bg-orange-100 overflow-hidden shrink-0">
                {c.profile?.avatar_url && (
                  <img src={c.profile.avatar_url} className="h-full w-full object-cover" />
                )}
              </div>
              <div className="flex-1">
                <p className="text-xs font-semibold">{c.profile?.display_name || "Usuário"}</p>
                <p className="text-sm">{c.content}</p>
              </div>
              {(user?.id === c.user_id || isAdmin) && (
                <button onClick={() => del(c.id)} className="text-red-500 p-1">
                  <Trash2 className="h-4 w-4" />
                </button>
              )}
            </div>
          ))}
        </div>
        <div className="flex gap-2 pt-2 border-t">
          <Input
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={user ? "Escreva um comentário..." : "Faça login para comentar"}
            disabled={!user || busy}
            onKeyDown={(e) => e.key === "Enter" && send()}
            maxLength={500}
          />
          <Button onClick={send} disabled={!user || busy || !text.trim()} className="bg-orange-600 hover:bg-orange-700">
            <Send className="h-4 w-4" />
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}
