import { createFileRoute, useNavigate } from "@tanstack/react-router";
import {
  Suspense,
  useEffect,
  useMemo,
  useState,
  type ChangeEvent,
  type FormEvent,
  type ReactNode,
} from "react";
import { AnimatePresence, motion } from "framer-motion";
import { toast } from "sonner";
import {
  ArrowLeft,
  Bell,
  BellRing,
  Camera,
  Check,
  ChevronRight,
  CircleUserRound,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  LockKeyhole,
  LogOut,
  Moon,
  Palette,
  Search,
  ShieldCheck,
  Smartphone,
  Sparkles,
  Sun,
  Trash2,
  UserRound,
  UsersRound,
  type LucideIcon,
} from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import {
  applyThemePreference,
  readThemePreference,
  saveThemePreference,
  type ThemePreference,
} from "@/lib/theme";
import {
  appleSpring,
  staggerContainer,
  staggerItem,
} from "@/components/motion/AppleMotion";

export const Route = createFileRoute("/_app/conta/configuracoes")({
  component: () => (
    <Suspense fallback={<div className="p-6 text-center text-sm text-muted-foreground">Carregando configurações...</div>}>
      <SettingsPage />
    </Suspense>
  ),
});

type SettingsView = "menu" | "profile" | "security" | "privacy" | "notifications" | "appearance" | "live";
type NotificationPreferences = { allow_promo: boolean; allow_price_alerts: boolean };
type BlockedUser = { id: string; displayName: string; avatarUrl: string | null; blockedAt: string };
type SettingsItem = { view: Exclude<SettingsView, "menu">; title: string; description: string; icon: LucideIcon };
type SettingsGroup = { title: string; items: SettingsItem[] };

const VIEW_TITLES: Record<Exclude<SettingsView, "menu">, string> = {
  profile: "Editar perfil",
  security: "Conta e segurança",
  privacy: "Privacidade",
  notifications: "Notificações",
  appearance: "Aparência",
  live: "Entrada nas lives",
};

const IMAGE_EXTENSIONS: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/gif": "gif",
};
const VIDEO_EXTENSIONS: Record<string, string> = {
  "video/mp4": "mp4",
  "video/webm": "webm",
  "video/quicktime": "mov",
};

function SettingsCard({ title, description, children }: { title?: string; description?: string; children: ReactNode }) {
  return (
    <motion.section
      layout
      initial={{ opacity: 0, y: 8, scale: 0.992 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      transition={appleSpring}
      className="apple-card overflow-hidden rounded-2xl border border-border bg-card"
    >
      {(title || description) && (
        <div className="border-b border-border px-4 py-3">
          {title && <h2 className="text-sm font-bold">{title}</h2>}
          {description && <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{description}</p>}
        </div>
      )}
      {children}
    </motion.section>
  );
}

function ToggleRow({ icon: Icon, title, description, checked, disabled, onCheckedChange }: {
  icon: LucideIcon;
  title: string;
  description: string;
  checked: boolean;
  disabled?: boolean;
  onCheckedChange: (checked: boolean) => void;
}) {
  return (
    <motion.div
      layout
      whileTap={{ scale: 0.992 }}
      transition={appleSpring}
      className="flex items-center gap-3 px-4 py-4"
    >
      <motion.div
        animate={{ scale: checked ? 1.06 : 1, rotate: checked ? 2 : 0 }}
        transition={appleSpring}
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-muted"
      >
        <Icon className="h-5 w-5" />
      </motion.div>
      <div className="min-w-0 flex-1">
        <p className="text-sm font-semibold">{title}</p>
        <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">{description}</p>
      </div>
      <Switch checked={checked} disabled={disabled} onCheckedChange={onCheckedChange} aria-label={title} />
    </motion.div>
  );
}

function SettingsPage() {
  const { user, profile, loading, refreshProfile, signOut } = useAuth();
  const navigate = useNavigate();
  const [view, setView] = useState<SettingsView>("menu");
  const [search, setSearch] = useState("");
  const [loadingSettings, setLoadingSettings] = useState(true);
  const [savingProfile, setSavingProfile] = useState(false);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [savingPrivacy, setSavingPrivacy] = useState(false);
  const [savingNotifications, setSavingNotifications] = useState(false);
  const [sendingPasswordEmail, setSendingPasswordEmail] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteFeedback, setDeleteFeedback] = useState("");
  const [profileForm, setProfileForm] = useState({ display_name: "", phone: "", bio: "" });
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);
  const [hideLastSeen, setHideLastSeen] = useState(false);
  const [blockedUsers, setBlockedUsers] = useState<BlockedUser[]>([]);
  const [notificationPreferences, setNotificationPreferences] = useState<NotificationPreferences>({
    allow_promo: true,
    allow_price_alerts: true,
  });
  const [themePreference, setThemePreferenceState] = useState<ThemePreference>("system");
  const [welcomeType, setWelcomeType] = useState<"off" | "animation" | "video">("animation");
  const [welcomeVideoUrl, setWelcomeVideoUrl] = useState<string | null>(null);
  const [welcomeSaving, setWelcomeSaving] = useState(false);
  const [welcomeUploading, setWelcomeUploading] = useState(false);

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, navigate, user]);

  useEffect(() => {
    const preference = readThemePreference();
    setThemePreferenceState(preference);
    applyThemePreference(preference);
  }, []);

  useEffect(() => {
    if (!user) return;
    let active = true;
    const loadSettings = async () => {
      setLoadingSettings(true);
      const [profileResult, privateResult, notificationResult, blocksResult] = await Promise.all([
        supabase.from("profiles").select("display_name,avatar_url,bio,hide_last_seen,welcome_type,welcome_video_url").eq("id", user.id).maybeSingle(),
        supabase.rpc("get_my_private_profile"),
        supabase.from("notification_preferences").select("allow_promo,allow_price_alerts").eq("user_id", user.id).maybeSingle(),
        supabase.from("blocked_users").select("blocked_id,created_at").eq("blocker_id", user.id).order("created_at", { ascending: false }),
      ]);
      if (profileResult.error) throw profileResult.error;
      if (privateResult.error) throw privateResult.error;
      if (notificationResult.error) throw notificationResult.error;
      if (blocksResult.error) throw blocksResult.error;

      const blocks = (blocksResult.data ?? []) as Array<{ blocked_id: string; created_at: string }>;
      const ids = blocks.map((item) => item.blocked_id);
      const profiles = ids.length
        ? await supabase.from("profiles_public").select("id,display_name,avatar_url").in("id", ids)
        : { data: [], error: null };
      if (profiles.error) throw profiles.error;
      if (!active) return;

      const privateData = privateResult.data as Array<{ phone?: string | null }> | { phone?: string | null } | null;
      const privateProfile = Array.isArray(privateData) ? privateData[0] : privateData;
      const publicProfile = profileResult.data;
      const byId = new Map((profiles.data ?? []).map((item) => [item.id, item]));

      setProfileForm({
        display_name: publicProfile?.display_name ?? "",
        phone: privateProfile?.phone ?? "",
        bio: publicProfile?.bio ?? "",
      });
      setAvatarUrl(publicProfile?.avatar_url ?? null);
      setHideLastSeen(Boolean(publicProfile?.hide_last_seen));
      setWelcomeType((publicProfile?.welcome_type as "off" | "animation" | "video") || "animation");
      setWelcomeVideoUrl(publicProfile?.welcome_video_url ?? null);
      setNotificationPreferences({
        allow_promo: notificationResult.data?.allow_promo ?? true,
        allow_price_alerts: notificationResult.data?.allow_price_alerts ?? true,
      });
      setBlockedUsers(blocks.map((item) => {
        const blocked = byId.get(item.blocked_id);
        return {
          id: item.blocked_id,
          displayName: blocked?.display_name?.trim() || "Usuário da AfiliShop",
          avatarUrl: blocked?.avatar_url ?? null,
          blockedAt: item.created_at,
        };
      }));
    };
    loadSettings()
      .catch((error) => {
        console.error("Load settings error:", error);
        toast.error("Não foi possível carregar todas as configurações.");
      })
      .finally(() => active && setLoadingSettings(false));
    return () => { active = false; };
  }, [user]);

  const groups = useMemo<SettingsGroup[]>(() => [
    {
      title: "Conta",
      items: [
        { view: "profile", title: "Editar perfil", description: "Foto, nome, bio e telefone", icon: CircleUserRound },
        { view: "security", title: "Conta e segurança", description: "Senha, acesso e exclusão da conta", icon: ShieldCheck },
      ],
    },
    {
      title: "Privacidade",
      items: [
        { view: "privacy", title: "Privacidade", description: "Status de atividade e contas bloqueadas", icon: LockKeyhole },
      ],
    },
    {
      title: "Preferências",
      items: [
        { view: "notifications", title: "Notificações", description: "Promoções e alertas de preço", icon: Bell },
        { view: "appearance", title: "Aparência", description: "Tema claro, escuro ou do aparelho", icon: Palette },
      ],
    },
    {
      title: "Recursos",
      items: [
        { view: "live", title: "Entrada nas lives", description: "Animação ou vídeo de apresentação", icon: Sparkles },
      ],
    },
  ], []);

  const filteredGroups = useMemo(() => {
    const term = search.trim().toLocaleLowerCase("pt-BR");
    if (!term) return groups;
    return groups
      .map((group) => ({
        ...group,
        items: group.items.filter((item) => (item.title + " " + item.description).toLocaleLowerCase("pt-BR").includes(term)),
      }))
      .filter((group) => group.items.length > 0);
  }, [groups, search]);

  const saveProfile = async (event: FormEvent) => {
    event.preventDefault();
    if (!user) return;
    const displayName = profileForm.display_name.trim();
    const bio = profileForm.bio.trim();
    if (displayName.length < 2) return toast.error("Digite um nome com pelo menos 2 caracteres.");
    if (bio.length > 160) return toast.error("A bio pode ter no máximo 160 caracteres.");
    setSavingProfile(true);
    const { error } = await supabase.from("profiles").update({
      display_name: displayName,
      phone: profileForm.phone.trim() || null,
      bio: bio || null,
      updated_at: new Date().toISOString(),
    }).eq("id", user.id);
    setSavingProfile(false);
    if (error) return toast.error(error.message);
    await refreshProfile();
    toast.success("Perfil atualizado.");
  };

  const uploadAvatar = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (!file || !user) return;
    event.target.value = "";
    const extension = IMAGE_EXTENSIONS[file.type];
    if (!extension) return toast.error("Escolha uma imagem válida.");
    if (file.size > 5 * 1024 * 1024) return toast.error("A foto deve ter no máximo 5 MB.");
    setUploadingAvatar(true);
    try {
      const path = `${user.id}/profile-${crypto.randomUUID()}.${extension}`;
      const { error: uploadError } = await supabase.storage.from("avatars").upload(path, file, { contentType: file.type, upsert: false });
      if (uploadError) throw uploadError;
      const { data: { publicUrl } } = supabase.storage.from("avatars").getPublicUrl(path);
      const { error } = await supabase.from("profiles").update({ avatar_url: publicUrl, updated_at: new Date().toISOString() }).eq("id", user.id);
      if (error) throw error;
      setAvatarUrl(publicUrl);
      await refreshProfile();
      toast.success("Foto de perfil atualizada.");
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Erro ao enviar a foto.");
    } finally {
      setUploadingAvatar(false);
    }
  };

  const setActivityStatus = async (enabled: boolean) => {
    if (!user) return;
    const previous = hideLastSeen;
    const next = !enabled;
    setHideLastSeen(next);
    setSavingPrivacy(true);
    const { error } = await supabase.from("profiles").update({ hide_last_seen: next }).eq("id", user.id);
    setSavingPrivacy(false);
    if (error) {
      setHideLastSeen(previous);
      return toast.error(error.message);
    }
    toast.success(enabled ? "Status de atividade ativado." : "Status ocultado.");
  };

  const unblockUser = async (blockedUserId: string) => {
    const { error } = await supabase.rpc("unblock_user", { target_user_id: blockedUserId });
    if (error) return toast.error(error.message);
    setBlockedUsers((current) => current.filter((item) => item.id !== blockedUserId));
    toast.success("Usuário desbloqueado.");
  };

  const updateNotificationPreference = async (key: keyof NotificationPreferences, enabled: boolean) => {
    if (!user) return;
    const previous = notificationPreferences;
    const next = { ...notificationPreferences, [key]: enabled };
    setNotificationPreferences(next);
    setSavingNotifications(true);
    const { error } = await supabase.from("notification_preferences").upsert({
      user_id: user.id,
      allow_promo: next.allow_promo,
      allow_price_alerts: next.allow_price_alerts,
      updated_at: new Date().toISOString(),
    }, { onConflict: "user_id" });
    setSavingNotifications(false);
    if (error) {
      setNotificationPreferences(previous);
      return toast.error(error.message);
    }
    toast.success("Preferência de notificação atualizada.");
  };

  const sendPasswordReset = async () => {
    if (!user?.email) return;
    setSendingPasswordEmail(true);
    const redirectTo = typeof window === "undefined" ? undefined : `${window.location.origin}/reset-password`;
    const { error } = await supabase.auth.resetPasswordForEmail(user.email, { redirectTo });
    setSendingPasswordEmail(false);
    if (error) return toast.error(error.message);
    toast.success("Enviamos o link de recuperação para seu email.");
  };

  const handleSignOut = async () => {
    toast.success("Saindo...");
    await signOut();
  };

  const handleDeleteAccount = async () => {
    setIsDeleting(true);
    try {
      const { error } = await supabase.rpc("delete_user_account");
      if (error) throw error;
      window.localStorage.clear();
      window.sessionStorage.clear();
      await supabase.auth.signOut();
      window.location.replace("/");
    } catch (error) {
      console.error("Delete account error:", error);
      toast.error(error instanceof Error ? `Erro ao excluir conta: ${error.message}` : "Não foi possível excluir sua conta.");
      setIsDeleting(false);
    }
  };

  const updateTheme = (preference: ThemePreference) => {
    setThemePreferenceState(preference);
    saveThemePreference(preference);
    toast.success("Tema atualizado.");
  };

  const uploadWelcomeVideo = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (!file || !user) return;
    event.target.value = "";
    const extension = VIDEO_EXTENSIONS[file.type];
    if (!extension) return toast.error("Envie um vídeo MP4, WebM ou MOV.");
    if (file.size > 15 * 1024 * 1024) return toast.error("O vídeo deve ter no máximo 15 MB.");
    setWelcomeUploading(true);
    try {
      const path = `${user.id}/welcome-${Date.now()}.${extension}`;
      const { error: uploadError } = await supabase.storage.from("avatars").upload(path, file, { contentType: file.type || "video/mp4", upsert: false });
      if (uploadError) throw uploadError;
      const { data: { publicUrl } } = supabase.storage.from("avatars").getPublicUrl(path);
      const { error } = await supabase.from("profiles").update({ welcome_video_url: publicUrl, welcome_type: "video" }).eq("id", user.id);
      if (error) throw error;
      setWelcomeVideoUrl(publicUrl);
      setWelcomeType("video");
      toast.success("Vídeo de entrada atualizado.");
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Não foi possível enviar o vídeo.");
    } finally {
      setWelcomeUploading(false);
    }
  };

  const updateWelcomeType = async (next: "off" | "animation" | "video") => {
    if (!user) return;
    if (next === "video" && !welcomeVideoUrl) return toast.error("Envie um vídeo antes de ativar essa opção.");
    const previous = welcomeType;
    setWelcomeType(next);
    setWelcomeSaving(true);
    const { error } = await supabase.from("profiles").update({ welcome_type: next }).eq("id", user.id);
    setWelcomeSaving(false);
    if (error) {
      setWelcomeType(previous);
      return toast.error(error.message);
    }
    toast.success("Entrada nas lives atualizada.");
  };

  if (!user) return null;

  const renderMenu = () => (
    <motion.div
      variants={staggerContainer}
      initial="hidden"
      animate="show"
      className="space-y-6"
    >
      <motion.button
        type="button"
        variants={staggerItem}
        whileTap={{ scale: 0.98 }}
        transition={appleSpring}
        onClick={() => navigate({ to: "/conta" })}
        className="apple-press flex w-full items-center gap-3 rounded-2xl bg-foreground p-4 text-left text-background"
        aria-label="Abrir meu perfil"
      >
        <Avatar className="h-14 w-14 border-2 border-background/20">
          <AvatarImage src={avatarUrl ?? undefined} />
          <AvatarFallback className="bg-primary text-primary-foreground">
            {profileForm.display_name.slice(0, 2).toUpperCase() || <UserRound className="h-5 w-5" />}
          </AvatarFallback>
        </Avatar>
        <div className="min-w-0 flex-1">
          <p className="truncate text-base font-bold">{profileForm.display_name || profile?.display_name || "Seu perfil"}</p>
          <p className="truncate text-xs text-background/65">{user.email}</p>
          <p className="mt-1 text-[11px] font-semibold text-primary">Ver perfil social</p>
        </div>
        {loadingSettings ? <Loader2 className="h-4 w-4 animate-spin text-primary" /> : <ChevronRight className="h-5 w-5 text-background/55" />}
      </motion.button>

      <div className="relative">
        <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
        <Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Pesquisar configurações" className="h-11 rounded-xl bg-muted pl-10" />
      </div>

      {filteredGroups.map((group) => (
        <motion.section key={group.title} variants={staggerItem}>
          <h2 className="mb-2 px-1 text-xs font-bold uppercase tracking-wider text-muted-foreground">{group.title}</h2>
          <div className="overflow-hidden rounded-2xl border border-border bg-card">
            {group.items.map((item, index) => (
              <motion.button
                key={item.view}
                type="button"
                disabled={loadingSettings}
                onClick={() => setView(item.view)}
                whileTap={{ scale: 0.985 }}
                transition={appleSpring}
                className={`apple-press flex w-full items-center gap-3 px-4 py-3.5 text-left transition hover:bg-muted/70 active:bg-muted ${index > 0 ? "border-t border-border" : ""}`}
              >
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-muted"><item.icon className="h-5 w-5" /></div>
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-semibold">{item.title}</p>
                  <p className="mt-0.5 truncate text-xs text-muted-foreground">{item.description}</p>
                </div>
                <ChevronRight className="h-4 w-4 text-muted-foreground" />
              </motion.button>
            ))}
          </div>
        </motion.section>
      ))}

      {!search.trim() && (
        <Button type="button" variant="outline" onClick={handleSignOut} className="h-12 w-full rounded-2xl">
          <LogOut className="mr-2 h-4 w-4" /> Sair da conta
        </Button>
      )}
    </motion.div>
  );

  const renderProfile = () => (
    <form onSubmit={saveProfile} className="space-y-5">
      <div className="flex flex-col items-center py-2">
        <div className="relative">
          <Avatar className="h-24 w-24 border-4 border-card shadow-lg">
            <AvatarImage src={avatarUrl ?? undefined} />
            <AvatarFallback className="bg-primary/15 text-xl font-bold text-primary">{profileForm.display_name.slice(0, 2).toUpperCase() || <UserRound className="h-7 w-7" />}</AvatarFallback>
          </Avatar>
          <label className="absolute bottom-0 right-0 flex h-9 w-9 cursor-pointer items-center justify-center rounded-full border-2 border-card bg-primary text-primary-foreground shadow-md">
            {uploadingAvatar ? <Loader2 className="h-4 w-4 animate-spin" /> : <Camera className="h-4 w-4" />}
            <input type="file" className="hidden" accept="image/jpeg,image/png,image/webp,image/gif" onChange={uploadAvatar} disabled={uploadingAvatar} />
          </label>
        </div>
      </div>
      <SettingsCard>
        <div className="space-y-4 p-4">
          <div><Label>Email</Label><Input value={user.email ?? ""} disabled className="mt-1.5" /></div>
          <div><Label>Nome de exibição</Label><Input value={profileForm.display_name} onChange={(event) => setProfileForm((current) => ({ ...current, display_name: event.target.value }))} maxLength={50} className="mt-1.5" /></div>
          <div><Label>Bio</Label><Textarea value={profileForm.bio} onChange={(event) => setProfileForm((current) => ({ ...current, bio: event.target.value }))} maxLength={160} rows={4} className="mt-1.5 resize-none" /></div>
          <div><Label>Telefone</Label><Input value={profileForm.phone} onChange={(event) => setProfileForm((current) => ({ ...current, phone: event.target.value }))} inputMode="tel" className="mt-1.5" /><p className="mt-1 text-[11px] text-muted-foreground">Seu telefone não aparece no perfil público.</p></div>
        </div>
      </SettingsCard>
      <Button type="submit" disabled={savingProfile || uploadingAvatar} className="h-12 w-full rounded-full">{savingProfile && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}Salvar alterações</Button>
    </form>
  );

  const renderSecurity = () => (
    <div className="space-y-5">
      <SettingsCard title="Acesso à conta" description="Gerencie sua senha e o acesso à sua conta.">
        <div className="flex items-center gap-3 px-4 py-4">
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-muted"><KeyRound className="h-5 w-5" /></div>
          <div className="min-w-0 flex-1"><p className="text-xs text-muted-foreground">Email conectado</p><p className="truncate text-sm font-semibold">{user.email}</p></div>
          <Check className="h-5 w-5 text-emerald-500" />
        </div>
        <div className="border-t border-border p-4">
          <Button type="button" variant="outline" onClick={sendPasswordReset} disabled={sendingPasswordEmail} className="h-11 w-full rounded-full">{sendingPasswordEmail && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}Redefinir senha por email</Button>
        </div>
      </SettingsCard>

      <SettingsCard title="Gerenciar conta" description="A exclusão é permanente e não pode ser desfeita.">
        <AlertDialog>
          <AlertDialogTrigger asChild>
            <button type="button" className="flex w-full items-center gap-3 px-4 py-4 text-left transition hover:bg-red-500/5">
              <div className="flex h-10 w-10 items-center justify-center rounded-full bg-red-500/10"><Trash2 className="h-5 w-5 text-red-500" /></div>
              <div className="flex-1"><p className="text-sm font-semibold text-red-500">Excluir conta</p><p className="text-xs text-muted-foreground">Apagar permanentemente sua conta e seus dados</p></div>
              <ChevronRight className="h-4 w-4 text-muted-foreground" />
            </button>
          </AlertDialogTrigger>
          <AlertDialogContent className="rounded-3xl">
            <AlertDialogHeader>
              <AlertDialogTitle>Excluir sua conta?</AlertDialogTitle>
              <AlertDialogDescription>Esta ação é irreversível. Seus dados, pontos e informações da conta serão removidos.</AlertDialogDescription>
            </AlertDialogHeader>
            <div className="rounded-2xl bg-muted p-3">
              <Label htmlFor="delete-feedback" className="text-xs">Quer contar o motivo? (opcional)</Label>
              <Textarea id="delete-feedback" value={deleteFeedback} onChange={(event) => setDeleteFeedback(event.target.value)} placeholder="Sua opinião ajuda a melhorar a AfiliShop" className="mt-2 min-h-24 resize-none bg-background" />
            </div>
            <AlertDialogFooter>
              <AlertDialogCancel disabled={isDeleting}>Cancelar</AlertDialogCancel>
              <AlertDialogAction onClick={handleDeleteAccount} disabled={isDeleting} className="bg-red-500 text-white hover:bg-red-600">{isDeleting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}Excluir conta definitivamente</AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
      </SettingsCard>
    </div>
  );

  const renderPrivacy = () => (
    <div className="space-y-5">
      <SettingsCard title="Atividade" description="Controle quando outras pessoas podem saber que você está online.">
        <ToggleRow icon={hideLastSeen ? EyeOff : Eye} title="Status de atividade" description="Se desligar, você também deixa de ver o status de outras pessoas." checked={!hideLastSeen} disabled={savingPrivacy} onCheckedChange={setActivityStatus} />
      </SettingsCard>
      <SettingsCard title="Contas bloqueadas" description="Pessoas bloqueadas não conseguem iniciar novas conversas com você.">
        {blockedUsers.length === 0 ? (
          <div className="px-5 py-8 text-center"><UsersRound className="mx-auto h-7 w-7 text-muted-foreground" /><p className="mt-2 text-sm font-semibold">Nenhuma conta bloqueada</p></div>
        ) : blockedUsers.map((blockedUser, index) => (
          <div key={blockedUser.id} className={`flex items-center gap-3 px-4 py-3 ${index > 0 ? "border-t border-border" : ""}`}>
            <Avatar className="h-10 w-10"><AvatarImage src={blockedUser.avatarUrl ?? undefined} /><AvatarFallback>{blockedUser.displayName.slice(0, 2).toUpperCase()}</AvatarFallback></Avatar>
            <div className="min-w-0 flex-1"><p className="truncate text-sm font-semibold">{blockedUser.displayName}</p><p className="text-[11px] text-muted-foreground">Bloqueado em {new Date(blockedUser.blockedAt).toLocaleDateString("pt-BR")}</p></div>
            <Button type="button" variant="outline" size="sm" onClick={() => unblockUser(blockedUser.id)} className="rounded-full">Desbloquear</Button>
          </div>
        ))}
      </SettingsCard>
    </div>
  );

  const renderNotifications = () => (
    <SettingsCard title="Escolha o que deseja receber">
      <ToggleRow icon={BellRing} title="Promoções e novidades" description="Ofertas, produtos novos e campanhas da AfiliShop." checked={notificationPreferences.allow_promo} disabled={savingNotifications} onCheckedChange={(enabled) => updateNotificationPreference("allow_promo", enabled)} />
      <div className="border-t border-border"><ToggleRow icon={Sparkles} title="Alertas de preço" description="Quedas de preço e novidades em produtos acompanhados." checked={notificationPreferences.allow_price_alerts} disabled={savingNotifications} onCheckedChange={(enabled) => updateNotificationPreference("allow_price_alerts", enabled)} /></div>
    </SettingsCard>
  );

  const renderAppearance = () => (
    <SettingsCard title="Tema do aplicativo">
      {([
        { value: "system", label: "Usar o tema do aparelho", icon: Smartphone },
        { value: "light", label: "Claro", icon: Sun },
        { value: "dark", label: "Escuro", icon: Moon },
      ] as const).map((option, index) => (
        <button key={option.value} type="button" onClick={() => updateTheme(option.value)} className={`flex w-full items-center gap-3 px-4 py-4 text-left hover:bg-muted/70 ${index > 0 ? "border-t border-border" : ""}`}>
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-muted"><option.icon className="h-5 w-5" /></div>
          <p className="flex-1 text-sm font-semibold">{option.label}</p>
          {themePreference === option.value && <Check className="h-5 w-5 text-primary" />}
        </button>
      ))}
    </SettingsCard>
  );

  const renderLive = () => (
    <div className="space-y-5">
      <SettingsCard title="Como sua chegada aparece">
        <div className="grid grid-cols-3 gap-2 p-4">
          {(["off", "animation", "video"] as const).map((option) => (
            <button key={option} type="button" disabled={welcomeSaving} onClick={() => updateWelcomeType(option)} className={`rounded-full border px-2 py-2.5 text-xs font-bold ${welcomeType === option ? "border-primary bg-primary text-primary-foreground" : "border-border"}`}>
              {option === "off" ? "Desligado" : option === "animation" ? "Animação" : "Meu vídeo"}
            </button>
          ))}
        </div>
      </SettingsCard>
      <SettingsCard title="Vídeo de entrada" description="MP4, WebM ou MOV de até 15 MB.">
        <div className="flex items-center gap-4 p-4">
          <div className="flex h-24 w-16 items-center justify-center overflow-hidden rounded-xl bg-black">{welcomeVideoUrl ? <video src={welcomeVideoUrl} className="h-full w-full object-cover" muted loop autoPlay playsInline preload="metadata" /> : <Camera className="h-5 w-5 text-white/45" />}</div>
          <div className="flex-1"><p className="text-sm font-semibold">{welcomeVideoUrl ? "Vídeo configurado" : "Nenhum vídeo enviado"}</p><label className="mt-3 inline-flex cursor-pointer items-center gap-2 rounded-full bg-primary px-4 py-2 text-xs font-bold text-primary-foreground">{welcomeUploading ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Camera className="h-3.5 w-3.5" />}{welcomeVideoUrl ? "Trocar vídeo" : "Enviar vídeo"}<input type="file" className="hidden" accept="video/mp4,video/webm,video/quicktime" onChange={uploadWelcomeVideo} disabled={welcomeUploading} /></label></div>
        </div>
      </SettingsCard>
    </div>
  );

  const renderCurrentView = () => {
    switch (view) {
      case "profile": return renderProfile();
      case "security": return renderSecurity();
      case "privacy": return renderPrivacy();
      case "notifications": return renderNotifications();
      case "appearance": return renderAppearance();
      case "live": return renderLive();
      default: return renderMenu();
    }
  };

  return (
    <div className="min-h-[calc(100dvh-7rem)] bg-background pb-24 text-foreground">
      <motion.header
        initial={{ opacity: 0, y: -10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={appleSpring}
        className="ios-glass sticky top-0 z-20 border-b"
      >
        <div className="mx-auto flex h-14 max-w-xl items-center gap-2 px-3">
          <Button type="button" variant="ghost" size="icon" onClick={() => view === "menu" ? navigate({ to: "/conta" }) : setView("menu")} className="shrink-0 rounded-full" aria-label="Voltar"><ArrowLeft className="h-5 w-5" /></Button>
          <h1 className="min-w-0 flex-1 truncate text-base font-bold">{view === "menu" ? "Configurações e privacidade" : VIEW_TITLES[view]}</h1>
        </div>
      </motion.header>
      <main className="mx-auto max-w-xl px-4 py-5">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div
            key={view}
            initial={{ opacity: 0, x: view === "menu" ? -12 : 16, scale: 0.995 }}
            animate={{ opacity: 1, x: 0, scale: 1 }}
            exit={{ opacity: 0, x: -10, scale: 0.998 }}
            transition={appleSpring}
          >
            {renderCurrentView()}
          </motion.div>
        </AnimatePresence>
      </main>
    </div>
  );
}
