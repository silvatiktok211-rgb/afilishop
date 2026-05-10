import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import type { Session, User } from "@supabase/supabase-js";
import { supabase } from "@/integrations/supabase/client";
import type { VerificationType } from "@/components/VerificationBadge";

export type AppRole = "admin" | "editor" | "user";

export type Profile = {
  display_name: string | null;
  phone: string | null;
  avatar_url: string | null;
  status: "active" | "suspended" | "banned";
  verification_type: VerificationType;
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
      const [{ data: rolesData }, { data: profileData }] = await Promise.all([
        supabase.from("user_roles").select("role").eq("user_id", uid),
        supabase.from("profiles").select("display_name, phone, avatar_url, status, verification_type").eq("id", uid).maybeSingle()
      ]);
      const p = profileData as Profile;
      setRoles(((rolesData ?? []) as { role: AppRole }[]).map((r) => r.role));
      setProfile(p);

      if (p && (p.status === "suspended" || p.status === "banned")) {
        await supabase.auth.signOut();
      }
    } catch (err) {
      console.error("Error loading user data:", err);
    }
  };

  const refreshProfile = async () => {
    if (!user) return;
    try {
      const { data } = await supabase.from("profiles").select("display_name, phone, avatar_url, status, verification_type").eq("id", user.id).maybeSingle();
      const p = data as Profile;
      setProfile(p);
      
      if (p && (p.status === "suspended" || p.status === "banned")) {
        await supabase.auth.signOut();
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
        if (isMounted) setLoading(false);
      } else {
        setRoles([]);
        setProfile(null);
        setLoading(false);
      }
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
          if (isMounted) setLoading(false);
        } else {
          setLoading(false);
        }
      } catch (err) {
        console.error("AuthProvider: Init error:", err);
        // Em caso de erro de rede ou sessão expirada, garante que não fique preso
        if (isMounted) {
          setLoading(false);
          setSession(null);
          setUser(null);
        }
      }
    };

    initAuth();

    return () => {
      isMounted = false;
      subscription.unsubscribe();
    };
  }, []);

  const isAdmin = roles.includes("admin");
  const isEditor = roles.includes("editor");
  const canManageProducts = roles.some(r => ["admin", "editor"].includes(r));

  const signOut = async () => {
    try {
      console.log("Starting signOut process...");
      // Forçar limpeza do armazenamento local para evitar estados persistentes
      window.localStorage.clear();
      window.sessionStorage.clear();
      
      const { error } = await supabase.auth.signOut();
      if (error) {
        // Se houver erro (ex: sessão já expirada ou problema de rede), 
        // ainda queremos limpar o estado local
        console.warn("Supabase signOut returned an error, proceeding with local cleanup:", error);
      }
      
      setSession(null);
      setUser(null);
      setRoles([]);
      setProfile(null);
      console.log("SignOut completed locally.");
    } catch (err) {
      console.error("Critical error during signOut:", err);
      // Fallback radical para garantir que o usuário saia
      setSession(null);
      setUser(null);
      setRoles([]);
      setProfile(null);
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
