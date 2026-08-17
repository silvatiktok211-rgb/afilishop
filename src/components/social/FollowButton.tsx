import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";
import { UserPlus, UserCheck, Loader2 } from "lucide-react";
import { toast } from "sonner";

export function FollowButton({
  targetUserId,
  onChange,
  size = "sm",
  hideWhenFollowing = false,
  compact = false,
}: {
  targetUserId: string;
  onChange?: (following: boolean) => void;
  size?: "sm" | "default" | "lg";
  hideWhenFollowing?: boolean;
  compact?: boolean;
}) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [following, setFollowing] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!user || user.id === targetUserId) return;
    let alive = true;
    supabase
      .from("user_follows")
      .select("follower_id")
      .eq("follower_id", user.id)
      .eq("following_id", targetUserId)
      .maybeSingle()
      .then(({ data }) => {
        if (alive) setFollowing(!!data);
      });
    return () => {
      alive = false;
    };
  }, [user, targetUserId]);

  if (user?.id === targetUserId) return null;
  if (hideWhenFollowing && following) return null;

  const toggle = async () => {
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    setBusy(true);
    try {
      if (following) {
        await supabase
          .from("user_follows")
          .delete()
          .eq("follower_id", user.id)
          .eq("following_id", targetUserId);
        setFollowing(false);
        onChange?.(false);
      } else {
        const { error } = await supabase
          .from("user_follows")
          .insert({ follower_id: user.id, following_id: targetUserId });
        if (error) throw error;
        setFollowing(true);
        onChange?.(true);
      }
    } catch (e: any) {
      toast.error(e.message || "Erro");
    } finally {
      setBusy(false);
    }
  };

  return (
    <Button
      size={size}
      onClick={(e) => {
        e.stopPropagation();
        if (!user) return navigate({ to: "/login" });
        toggle();
      }}
      disabled={busy}
      className={[
        compact ? "h-7 px-3 text-[11px] font-black rounded-full" : "",
        following
          ? "bg-white text-orange-600 border border-orange-500 hover:bg-orange-50"
          : "bg-gradient-to-r from-orange-500 to-orange-600 text-white hover:opacity-90",
      ].filter(Boolean).join(" ")}
    >
      {busy ? (
        <Loader2 className="h-4 w-4 animate-spin" />
      ) : following ? (
        <>
          <UserCheck className={compact ? "h-3 w-3 mr-1" : "h-4 w-4 mr-1"} /> Seguindo
        </>
      ) : (
        <>
          <UserPlus className={compact ? "h-3 w-3 mr-1" : "h-4 w-4 mr-1"} /> Seguir
        </>
      )}
    </Button>
  );
}
