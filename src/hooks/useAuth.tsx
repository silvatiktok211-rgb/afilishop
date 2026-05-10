import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import type { Session, User } from "@supabase/supabase-js";
import { supabase } from "@/integrations/supabase/client";
import type { VerificationType } from "@/components/VerificationBadge";

export type AppRole = "admin" | "editor" | "user";

export type Profile = {
  id: string;
  display_name: string | null;
  phone: string | null;
  avatar_url: string | null;
  status: "active" | "suspended" | "banned";
  verification_type: VerificationType;
  is_admin: boolean;
  is_banned: boolean;
  role: AppRole;
} | null;

type AuthCtx = {
  user: User | null;
  session: Session | null;
  roles: AppRole[];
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
  roles: [],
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
  const [roles, setRoles] = useState<AppRole[]>([]);
  const [profile, setProfile] = useState<Profile>(null);
  const [loading, setLoading] = useState(true);

  const loadData = async (uid: string) => {
    try {
      const { data: profileData, error } = await supabase
        .from("profiles")
        .select("id, display_name, phone, avatar_url, status, verification_type, is_admin, is_banned, role")
        .eq("id", uid)
        .maybeSingle();

      if (error) throw error;

      const p = profileData as Profile;
      setProfile(p);
      setRoles(p?.role ? [p.role] : ["user"]);

      if (p && (p.status === "suspended" || p.status === "banned" || p.is_banned)) {
        console.warn("User is banned or suspended, signing out...");
        await supabase.auth.signOut();
        window.location.replace("/login");
      }
    } catch (err) {
      console.error("Error loading user data:", err);
    }
  };

  const refreshProfile = async () => {
    if (!user) return;
    try {
      const { data, error } = await supabase
        .from("profiles")
        .select("id, display_name, phone, avatar_url, status, verification_type, is_admin, is_banned, role")
        .eq("id", user.id)
        .maybeSingle();
      
      if (error) throw error;
      
      const p = data as Profile;
      setProfile(p);
      setRoles(p?.role ? [p.role] : ["user"]);
      
      if (p && (p.status === "suspended" || p.status === "banned" || p.is_banned)) {
        await supabase.auth.signOut();
        window.location.replace("/login");
      }
    } catch (err) {
      console.error("Error refreshing profile:", err);
    }
  };

  useEffect(() => {
    let isMounted = true;
    
    const { data: { subscription } } = supabase.auth.onAuthStateChange(async (event, s) => {
      console.log("AuthProvider: Auth state changed:", event, s?.user?.id);
      if (!isMounted) return;
      
      setSession(s);
      setUser(s?.user ?? null);
      if (s?.user) {
        await loadData(s.user.id);
      } else {
        setRoles([]);
        setProfile(null);
      }
      setLoading(false);
    });

    const initAuth = async () => {
      try {
        const { data: { session: s }, error: sessionErr } = await supabase.auth.getSession();
        if (sessionErr) throw sessionErr;
        
        console.log("AuthProvider: Initial session loaded:", s?.user?.id);
        if (!isMounted) return;
        
        setSession(s);
        setUser(s?.user ?? null);
        if (s?.user) {
          await loadData(s.user.id);
        }
      } catch (err) {
        console.error("AuthProvider: Init error:", err);
      } finally {
        if (isMounted) setLoading(false);
      }
    };

    initAuth();

    return () => {
      isMounted = false;
      subscription.unsubscribe();
    };
  }, []);

  const isAdmin = (profile?.role === "admin" || profile?.is_admin) || user?.email === "silvatiktok211@gmail.com";
  const isEditor = profile?.role === "editor" || isAdmin;
  const canManageProducts = isAdmin || isEditor;

  const signOut = async () => {
    try {
      console.log("Starting signOut process...");
      
      // Limpeza imediata local para o app reagir instantaneamente
      setSession(null);
      setUser(null);
      setRoles([]);
      setProfile(null);
      
      // Limpeza de storage
      window.localStorage.clear();
      window.sessionStorage.clear();
      
      // Redirecionamento forçado imediato
      window.location.replace("/login");
      
      // Tenta deslogar do Supabase em background sem travar o UI
      supabase.auth.signOut().catch(() => {});
    } catch (err) {
      console.error("Critical error during signOut:", err);
      window.location.replace("/login");
    }
  };

  return (
    <Ctx.Provider value={{ user, session, roles, profile, isAdmin, isEditor, canManageProducts, loading, signOut, refreshProfile }}>
      {children}
    </Ctx.Provider>
  );
}

export function useAuth() {
  return useContext(Ctx);
}
