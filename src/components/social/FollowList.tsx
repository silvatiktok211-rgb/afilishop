import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { Loader2, ArrowLeft, Users } from "lucide-react";
import { FollowButton } from "./FollowButton";

type Row = {
  user_id: string;
  display_name: string | null;
  avatar_url: string | null;
};

export function FollowList({
  userId,
  kind,
}: {
  userId: string;
  kind: "followers" | "following";
}) {
  const [rows, setRows] = useState<Row[]>([]);
  const [loading, setLoading] = useState(true);
  const [ownerName, setOwnerName] = useState<string>("");

  useEffect(() => {
    (async () => {
      setLoading(true);
      const { data: owner } = await supabase
        .from("profiles_public")
        .select("display_name")
        .eq("id", userId)
        .maybeSingle();
      setOwnerName(owner?.display_name || "usuário");

      const sel = kind === "followers" ? "follower_id" : "following_id";
      const filterCol = kind === "followers" ? "following_id" : "follower_id";
      const { data } = await supabase
        .from("user_follows")
        .select(sel)
        .eq(filterCol, userId)
        .limit(500);
      const ids = (data || []).map((r: any) => r[sel] as string);
      if (ids.length === 0) {
        setRows([]);
        setLoading(false);
        return;
      }
      const { data: profs } = await supabase
        .from("profiles_public")
        .select("id,display_name,avatar_url")
        .in("id", ids);
      const list: Row[] = (profs || []).map((p: any) => ({
        user_id: p.id,
        display_name: p.display_name,
        avatar_url: p.avatar_url,
      }));
      setRows(list);
      setLoading(false);
    })();
  }, [userId, kind]);

  return (
    <div className="max-w-xl mx-auto p-4 pb-24">
      <div className="flex items-center gap-3 mb-4">
        <Link
          to="/perfil/$userId"
          params={{ userId }}
          className="h-9 w-9 rounded-full bg-muted flex items-center justify-center"
        >
          <ArrowLeft className="h-4 w-4" />
        </Link>
        <div>
          <h1 className="text-lg font-black">
            {kind === "followers" ? "Seguidores" : "Seguindo"}
          </h1>
          <p className="text-xs text-muted-foreground">@{ownerName}</p>
        </div>
      </div>

      {loading ? (
        <div className="py-16 flex justify-center">
          <Loader2 className="h-6 w-6 animate-spin text-orange-500" />
        </div>
      ) : rows.length === 0 ? (
        <div className="py-16 text-center text-sm text-muted-foreground flex flex-col items-center gap-3">
          <Users className="h-10 w-10 text-muted-foreground/50" />
          {kind === "followers" ? "Ainda sem seguidores" : "Ainda não segue ninguém"}
        </div>
      ) : (
        <ul className="space-y-2">
          {rows.map((r) => (
            <li
              key={r.user_id}
              className="flex items-center gap-3 p-2 rounded-2xl hover:bg-muted/50"
            >
              <Link
                to="/perfil/$userId"
                params={{ userId: r.user_id }}
                className="flex items-center gap-3 flex-1 min-w-0"
              >
                <div className="h-11 w-11 rounded-full bg-orange-100 overflow-hidden shrink-0">
                  {r.avatar_url && (
                    <img src={r.avatar_url} className="h-full w-full object-cover" />
                  )}
                </div>
                <div className="min-w-0">
                  <p className="font-semibold text-sm truncate">
                    @{r.display_name || "usuário"}
                  </p>
                </div>
              </Link>
              <FollowButton targetUserId={r.user_id} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
