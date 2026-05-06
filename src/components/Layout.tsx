import { Link, Outlet, useNavigate, useRouterState } from "@tanstack/react-router";
import { Search, Heart, Home, LayoutGrid, User as UserIcon, ShieldCheck } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Input } from "@/components/ui/input";
import { useAuth } from "@/hooks/useAuth";

export function Layout() {
  const navigate = useNavigate();
  const { user, isAdmin } = useAuth();
  const [q, setQ] = useState("");
  const path = useRouterState({ select: (s) => s.location.pathname });

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    if (q.trim()) navigate({ to: "/busca", search: { q: q.trim() } });
  };

  const navItem = (to: string, Icon: typeof Home, label: string, active: boolean) => (
    <Link
      key={to}
      to={to}
      className={`flex flex-1 flex-col items-center gap-0.5 py-2 text-xs transition-colors ${active ? "text-primary" : "text-muted-foreground"}`}
    >
      <Icon className="h-5 w-5" strokeWidth={active ? 2.4 : 2} />
      <span>{label}</span>
    </Link>
  );

  return (
    <div className="min-h-screen bg-background pb-20 md:pb-0">
      <header className="sticky top-0 z-40 border-b border-border bg-card/95 backdrop-blur supports-[backdrop-filter]:bg-card/80">
        <div className="mx-auto flex max-w-6xl items-center gap-3 px-4 py-3">
          <Link to="/" className="flex shrink-0 items-center gap-2">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-primary text-primary-foreground font-display font-bold">
              A
            </div>
            <span className="hidden text-lg font-display font-bold tracking-tight sm:inline">
              AfiliShop
            </span>
          </Link>
          <form onSubmit={onSearch} className="relative flex-1">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Buscar produtos..."
              className="h-10 rounded-full bg-secondary pl-9 border-0 focus-visible:ring-1 focus-visible:ring-primary"
            />
          </form>
          <nav className="hidden items-center gap-2 md:flex">
            <Link to="/favoritos" className="rounded-full p-2 hover:bg-secondary"><Heart className="h-5 w-5" /></Link>
            {isAdmin && (
              <Link to="/admin" className="rounded-full p-2 hover:bg-secondary text-primary"><ShieldCheck className="h-5 w-5" /></Link>
            )}
            {user ? (
              <Link to="/conta" className="rounded-full bg-secondary px-3 py-1.5 text-sm font-medium hover:bg-accent">Conta</Link>
            ) : (
              <Link to="/login" className="rounded-full bg-primary px-4 py-1.5 text-sm font-semibold text-primary-foreground hover:opacity-90">Entrar</Link>
            )}
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-6xl">
        <Outlet />
      </main>

      <nav className="fixed bottom-0 left-0 right-0 z-40 flex border-t border-border bg-card md:hidden">
        {navItem("/", Home, "Início", path === "/")}
        {navItem("/busca", LayoutGrid, "Explorar", path.startsWith("/busca") || path.startsWith("/categoria"))}
        {navItem("/favoritos", Heart, "Favoritos", path === "/favoritos")}
        {isAdmin && navItem("/admin", ShieldCheck, "Admin", path.startsWith("/admin"))}
        {navItem(user ? "/conta" : "/login", UserIcon, user ? "Conta" : "Entrar", path === "/conta" || path === "/login")}
      </nav>
    </div>
  );
}
