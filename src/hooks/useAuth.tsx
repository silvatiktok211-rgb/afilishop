import { createContext, useContext, useEffect, useState, type ReactNode, useCallback } from "react";
import type { Session, User } from "@supabase/supabase-js";
import { supabase } from "@/integrations/supabase/client";
import { toast } from "sonner";
import type { VerificationType } from "@/components/VerificationBadge";

export type AppRole = "admin" | "editor" | "user";

export type Profile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  bio: string | null;
  status: "active" | "suspended" | "banned";
  is_admin: boolean;
  is_banned: boolean;
  role: AppRole;
  verification_type: VerificationType;
} | null;

type RoleRow = { role: AppRole };

type AuthCtx = {
  user: User | null;
  session: Session | null;
  profile: Profile;
  isAdmin: boolean;
  isEditor: boolean;
  canManageProducts: boolean;
  loading: boolean;
  signOut: () => Promise<void>;
  refreshProfile: () => Promise<void>;
  getDashboardRoute: () => "/" | "/admin" | "/admin/conteudo";
};

const Ctx = createContext<AuthCtx>({
  user: null,
  session: null,
  profile: null,
  isAdmin: false,
  isEditor: false,
  canManageProducts: false,
  loading: true,
  signOut: async () => {},
  refreshProfile: async () => {},
  getDashboardRoute: () => "/",
});

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<Profile>(null);
  const [roles, setRoles] = useState<AppRole[]>([]);
  const [loading, setLoading] = useState(true);

  const signOut = useCallback(async () => {
    try {
      // Immediate UI update
      setSession(null);
      setUser(null);
      setProfile(null);
      setRoles([]);

      // Clear all storage for absolute logout
      window.localStorage.clear();
      window.sessionStorage.clear();

      // Normal logout ends only this browser session. A separate
      // "logout all devices" action must be explicit because global sign-out
      // revokes refresh sessions on the user's other devices too.
      await supabase.auth
        .signOut({ scope: "local" })
        .catch((err) => console.error("SignOut error:", err));

      window.location.replace("/login");
    } catch (err) {
      console.error("Auth: SignOut error:", err);
      window.location.replace("/login");
    }
  }, []);

  const loadProfile = useCallback(
    async (uid: string) => {
      try {
        const { data, error } = await supabase
          .from("profiles")
          .select(
            "id, display_name, avatar_url, bio, status, is_admin, is_banned, role, verification_type, streak_atual, streak_maximo, beneficio_streak, ultimo_acesso",
          )
          .eq("id", uid)
          .maybeSingle();

        if (error) throw error;

        const p = data as Profile;

        const { data: roleRows, error: rolesError } = await supabase
          .from("user_roles")
          .select("role")
          .eq("user_id", uid);

        if (rolesError) {
          console.error("Auth: Error loading roles:", rolesError);
        }

        // Authorization comes only from the protected user_roles table.
        // profiles.role/is_admin are legacy presentation fields and must never
        // grant privileged UI or routing access.
        const nextRoles = Array.from(
          new Set(((roleRows ?? []) as RoleRow[]).map((row) => row.role)),
        );

        setProfile(p);
        setRoles(nextRoles);

        // Ban/Suspension check
        if (p && (p.status === "suspended" || p.status === "banned" || p.is_banned)) {
          console.warn("Auth: User restricted, signing out.");
          toast.error("Sua conta está restrita.");
          await signOut();
          return null;
        }
        return p;
      } catch (err) {
        console.error("Auth: Error loading profile:", err);
        setRoles([]);
        return null;
      }
    },
    [signOut],
  );

  const refreshProfile = async () => {
    if (user) await loadProfile(user.id);
  };

  // Auth subscription — runs ONCE. Avoid awaiting inside the callback to
  // prevent deadlocks per Supabase guidance; defer profile loading.
  useEffect(() => {
    let isMounted = true;

    const {
      data: { subscription },
    } = supabase.auth.onAuthStateChange((_event, s) => {
      if (!isMounted) return;
      setSession(s);
      setUser(s?.user ?? null);

      if (s?.user) {
        // Defer Supabase calls out of the auth callback
        setTimeout(() => {
          if (!isMounted) return;
          loadProfile(s.user.id).finally(() => {
            if (isMounted) setLoading(false);
          });
        }, 0);
      } else {
        setProfile(null);
        setRoles([]);
        setLoading(false);
      }
    });

    // Initial session restore
    supabase.auth.getSession().then(({ data: { session: initialSession } }) => {
      if (!isMounted) return;
      setSession(initialSession);
      setUser(initialSession?.user ?? null);
      if (initialSession?.user) {
        loadProfile(initialSession.user.id).finally(() => {
          if (isMounted) setLoading(false);
        });
      } else {
        setLoading(false);
      }
    }).catch((err) => {
      console.error("Auth: getSession error:", err);
      if (isMounted) setLoading(false);
    });

    return () => {
      isMounted = false;
      subscription.unsubscribe();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Atualiza streak diário (1x por sessão)
  useEffect(() => {
    if (!user?.id) return;
    const key = `streak-touched-${user.id}-${new Date().toDateString()}`;
    if (typeof window !== "undefined" && window.sessionStorage.getItem(key)) return;
    Promise.resolve(supabase.rpc("touch_user_streak")).then(() => {
      if (typeof window !== "undefined") window.sessionStorage.setItem(key, "1");
    }).catch((e: unknown) => console.error("[streak] error", e));
  }, [user?.id]);

  // Realtime ban check — separate effect so re-subscription only happens
  // when the user id actually changes.
  useEffect(() => {
    if (!user?.id) return;
    const channel = supabase
      .channel(`profile-${user.id}`)
      .on(
        "postgres_changes",
        {
          event: "UPDATE",
          schema: "public",
          table: "profiles",
          filter: `id=eq.${user.id}`,
        },
        (payload) => {
          const p = payload.new as any;
          if (p.status === "suspended" || p.status === "banned" || p.is_banned) {
            console.warn("Auth: User restricted via realtime.");
            signOut();
          }
        },
      )
      .subscribe();

    return () => {
      supabase.removeChannel(channel);
    };
  }, [user?.id, signOut]);

  const isAdmin = roles.includes("admin");
  const isEditor = roles.includes("editor") || isAdmin;
  const canManageProducts = isAdmin || isEditor;

  const getDashboardRoute = useCallback((): "/" | "/admin" | "/admin/conteudo" => {
    if (roles.includes("admin")) return "/admin";
    if (roles.includes("editor")) return "/admin/conteudo";
    return "/";
  }, [roles]);

  return (
    <Ctx.Provider
      value={{
        user,
        session,
        profile,
        isAdmin,
        isEditor,
        canManageProducts,
        loading,
        signOut,
        refreshProfile,
        getDashboardRoute,
      }}
    >
      {children}
    </Ctx.Provider>
  );
}

export function useAuth() {
  const context = useContext(Ctx);
  if (context === undefined) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return context;
}

