import { createFileRoute, Outlet, useNavigate } from "@tanstack/react-router";
import { useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";

export const Route = createFileRoute("/_app/admin")({
  component: AdminGate,
});

function AdminGate() {
  const { user, isAdmin, isEditor, loading } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    if (loading) return;
    if (!user) {
      console.log("AdminGate: No user, redirecting to login");
      navigate({ to: "/login" });
    } else if (!isAdmin && !isEditor) {
      console.log("AdminGate: Not authorized, redirecting to home");
      navigate({ to: "/" });
    }
  }, [user, isAdmin, isEditor, loading, navigate]);

  if (loading) {
    return (
      <div className="flex flex-col items-center justify-center min-h-[60vh] gap-4">
        <div className="h-10 w-10 animate-spin rounded-full border-4 border-primary border-t-transparent" />
        <p className="text-sm text-muted-foreground font-medium">Verificando permissões de acesso...</p>
      </div>
    );
  }

  if (!user || (!isAdmin && !isEditor)) {
    return null;
  }

  return (
    <div className="px-4 py-6 md:px-8 max-w-7xl mx-auto">
      <header className="mb-8 flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-display font-black tracking-tighter">
            PAINEL <span className="text-primary">ADMIN</span>
          </h1>
          <p className="text-sm text-muted-foreground mt-1">
            Gestão sistêmica de produtos, banners e configurações.
          </p>
        </div>
      </header>
      <Outlet />
    </div>
  );
}
