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
    if (!user) {
      console.log("AdminGate: No user, redirecting to login");
      navigate({ to: "/login" });
    } else if (!canManageProducts) {
      console.log("AdminGate: Not authorized, redirecting to home");
      navigate({ to: "/" });
    }
  }, [user, canManageProducts, loading, navigate]);

  if (loading) {
    return <div className="p-10 text-center text-sm text-muted-foreground">Verificando permissões...</div>;
  }

  if (!user || !canManageProducts) {
    return null;
  }

  return <Outlet />;
}
