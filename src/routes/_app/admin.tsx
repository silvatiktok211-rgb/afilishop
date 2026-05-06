import { createFileRoute, Outlet, useNavigate } from "@tanstack/react-router";
import { useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";

export const Route = createFileRoute("/_app/admin")({
  component: AdminGate,
});

function AdminGate() {
  const { user, canManageProducts, loading } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    if (loading) return;
    if (!user) navigate({ to: "/login" });
    else if (!canManageProducts) navigate({ to: "/" });
  }, [user, canManageProducts, loading, navigate]);

  if (loading || !user || !canManageProducts) {
    return <div className="p-6 text-sm text-muted-foreground">Verificando permissões...</div>;
  }
  return <Outlet />;
}
