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

      // Fire and forget or quick wait
      supabase.auth.signOut().catch((err) => console.error("SignOut error:", err));

      // Instant redirect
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
            "id, display_name, avatar_url, status, is_admin, is_banned, role, verification_type",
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

        const nextRoles = Array.from(
          new Set([
            ...((roleRows ?? []) as RoleRow[]).map((row) => row.role),
            ...(p?.role ? [p.role] : []),
            ...(p?.is_admin ? ["admin" as AppRole] : []),
          ]),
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

  const handleAuthChange = useCallback(
    async (s: Session | null) => {
      setSession(s);
      setUser(s?.user ?? null);

      if (s?.user) {
        await loadProfile(s.user.id);
      } else {
        setProfile(null);
        setRoles([]);
      }
      setLoading(false);
    },
    [loadProfile],
  );

  useEffect(() => {
    let isMounted = true;

    // Initial session check
    const init = async () => {
      const {
        data: { session: initialSession },
      } = await supabase.auth.getSession();
      if (isMounted) await handleAuthChange(initialSession);
    };

    init();

    // Listen for auth changes
    const {
      data: { subscription },
    } = supabase.auth.onAuthStateChange(async (_event, s) => {
      console.log("Auth: State change event:", _event);
      if (isMounted) await handleAuthChange(s);
    });

    // Realtime ban check
    let profileSubscription: any = null;
    if (user?.id) {
      profileSubscription = supabase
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
    }

    return () => {
      isMounted = false;
      subscription.unsubscribe();
      if (profileSubscription) supabase.removeChannel(profileSubscription);
    };
  }, [handleAuthChange, user?.id, signOut]);

  const isAdmin = !!(
    roles.includes("admin") ||
    profile?.role === "admin" ||
    profile?.is_admin === true
  );
  const isEditor = !!(roles.includes("editor") || profile?.role === "editor" || isAdmin);
  const canManageProducts = !!(isAdmin || isEditor);

  // New Routing Logic for specific requirements
  const getDashboardRoute = useCallback(() => {
    const role = profile?.role || "user";
    console.log(`Auth: Routing for role ${role}`);
    switch (role) {
      case "admin":
        return "/admin";
      case "editor":
        return "/admin/conteudo";
      default:
        return "/";
    }
  }, [profile]);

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
        // @ts-ignore - added to context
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
