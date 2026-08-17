import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";
import { Check, Loader2, Plus, UserCheck, UserPlus } from "lucide-react";
import { toast } from "sonner";

type FollowButtonProps = {
  targetUserId: string;
  onChange?: (following: boolean) => void;
  size?: "sm" | "default" | "lg";
  hideWhenFollowing?: boolean;
  compact?: boolean;
  iconOnly?: boolean;
  className?: string;
};

export function FollowButton({
  targetUserId,
  onChange,
  size = "sm",
  hideWhenFollowing = false,
  compact = false,
  iconOnly = false,
  className = "",
}: FollowButtonProps) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [following, setFollowing] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!user || user.id === targetUserId) {
      setFollowing(false);
      return;
    }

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
        const { error } = await supabase
          .from("user_follows")
          .delete()
          .eq("follower_id", user.id)
          .eq("following_id", targetUserId);
        if (error) throw error;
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
    } catch (error) {
      const message = error instanceof Error ? error.message : "Não foi possível atualizar o perfil";
      toast.error(message);
    } finally {
      setBusy(false);
    }
  };

  const handleClick = (event: React.MouseEvent<HTMLButtonElement>) => {
    event.preventDefault();
    event.stopPropagation();
    void toggle();
  };

  if (iconOnly) {
    return (
      <button
        type="button"
        onClick={handleClick}
        disabled={busy}
        aria-label={following ? "Deixar de seguir" : "Seguir criador"}
        aria-pressed={following}
        className={`grid h-[22px] w-[22px] place-items-center rounded-full border-2 border-black bg-primary text-primary-foreground shadow-[0_2px_8px_rgba(0,0,0,0.45)] transition-transform active:scale-90 disabled:opacity-60 ${className}`}
      >
        {busy ? (
          <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
        ) : following ? (
          <Check className="h-3 w-3" strokeWidth={3} aria-hidden="true" />
        ) : (
          <Plus className="h-3.5 w-3.5" strokeWidth={3} aria-hidden="true" />
        )}
      </button>
    );
  }

  return (
    <Button
      size={size}
      onClick={handleClick}
      disabled={busy}
      className={[
        compact ? "h-7 rounded-full px-3 text-[11px] font-black" : "",
        following
          ? "border border-orange-500 bg-white text-orange-600 hover:bg-orange-50"
          : "bg-gradient-to-r from-orange-500 to-orange-600 text-white hover:opacity-90",
        className,
      ]
        .filter(Boolean)
        .join(" ")}
    >
      {busy ? (
        <Loader2 className="h-4 w-4 animate-spin" />
      ) : following ? (
        <>
          <UserCheck className={compact ? "mr-1 h-3 w-3" : "mr-1 h-4 w-4"} /> Seguindo
        </>
      ) : (
        <>
          <UserPlus className={compact ? "mr-1 h-3 w-3" : "mr-1 h-4 w-4"} /> Seguir
        </>
      )}
    </Button>
  );
}
