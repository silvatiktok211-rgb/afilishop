import { useSettings } from "@/hooks/useSettings";

export type LoginConfig = {
  mode: "logo" | "full";
  background_url: string;
};

export type SplashConfig = {
  image_url: string;
  enabled: boolean;
};

// Both configs live in site_settings, which is already loaded once through the
// shared cache — no extra requests per component.

export function useLoginConfig() {
  const { settings, loading } = useSettings();
  const value = settings.login_config as Partial<LoginConfig> | undefined;
  const config: LoginConfig = {
    mode: value?.mode === "full" ? "full" : "logo",
    background_url: value?.background_url ?? "",
  };
  return { config, loading };
}

export function useSplashConfig() {
  const { settings, loading } = useSettings();
  const value = settings.splash_config as Partial<SplashConfig> | undefined;
  return {
    image_url: value?.image_url || "",
    enabled: value?.enabled !== false,
    loading,
  };
}
