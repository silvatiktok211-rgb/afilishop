import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Loader2, Search } from "lucide-react";
import { toast } from "sonner";

type Profile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
};

type Props = {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  title?: string;
  /** Called with the conversation id after start_conversation succeeds */
  onPick: (conversationId: string, targetUser: Profile) => void;
};

export function UserPickerDialog({ open, onOpenChange, title = "Nova conversa", onPick }: Props) {
  const { user } = useAuth();
  const [q, setQ] = useState("");
  const [results, setResults] = useState<Profile[]>([]);
  const [loading, setLoading] = useState(false);
  const [picking, setPicking] = useState<string | null>(null);

  useEffect(() => {
    if (!open || !user) return;
    let active = true;
    const run = async () => {
      setLoading(true);
      const term = q.trim();
      const query = supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .neq("id", user.id)
        .eq("is_banned", false)
        .order("display_name", { ascending: true })
        .limit(20);
      if (term) query.ilike("display_name", `%${term}%`);
      const { data } = await query;
      if (active) {
        setResults((data || []) as Profile[]);
        setLoading(false);
      }
    };
    const t = setTimeout(run, 200);
    return () => {
      active = false;
      clearTimeout(t);
    };
  }, [q, open, user]);

  const pick = async (p: Profile) => {
    if (!user) return;
    setPicking(p.id);
    const { data, error } = await supabase.rpc("start_conversation", { target_user_id: p.id });
    setPicking(null);
    if (error) {
      toast.error(error.message);
      return;
    }
    onPick(data as string, p);
    onOpenChange(false);
    setQ("");
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[85dvh] max-w-md p-0 overflow-hidden">
        <DialogHeader className="px-4 pt-4">
          <DialogTitle>{title}</DialogTitle>
        </DialogHeader>
        <div className="px-4 pb-3 pt-2">
          <div className="relative">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground" />
            <input
              autoFocus
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Buscar por nome ou @usuário"
              className="w-full h-10 pl-9 pr-3 rounded-full border border-[#E5E7EB] bg-[#F5F5F5] text-sm focus:outline-none focus:ring-2 focus:ring-[#FF6B00]/30"
            />
          </div>
        </div>
        <div className="max-h-[60vh] overflow-y-auto px-2 pb-3">
          {loading ? (
            <div className="py-8 flex justify-center">
              <Loader2 className="h-5 w-5 animate-spin text-[#FF6B00]" />
            </div>
          ) : results.length === 0 ? (
            <p className="text-center text-xs text-muted-foreground py-6">
              {q ? "Nenhum usuário encontrado" : "Comece a digitar para buscar"}
            </p>
          ) : (
            results.map((p) => (
              <button
                key={p.id}
                onClick={() => pick(p)}
                disabled={picking === p.id}
                className="w-full flex items-center gap-3 px-2 py-2 rounded-xl hover:bg-[#FFF1E6] transition text-left disabled:opacity-50"
              >
                <div className="h-10 w-10 rounded-full bg-[#FFF1E6] overflow-hidden flex-shrink-0">
                  {p.avatar_url && <img src={p.avatar_url} loading="lazy" decoding="async" className="h-full w-full object-cover" alt="" />}
                </div>
                <div className="flex-1 min-w-0">
                  <p className="text-sm font-semibold truncate">{p.display_name || "Usuário"}</p>
                  <p className="text-[11px] text-muted-foreground truncate">@{(p.display_name || "user").toLowerCase().replace(/\s+/g, "")}</p>
                </div>
                {picking === p.id && <Loader2 className="h-4 w-4 animate-spin text-[#FF6B00]" />}
              </button>
            ))
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
}
