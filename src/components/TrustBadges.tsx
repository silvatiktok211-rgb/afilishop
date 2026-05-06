import { ShieldCheck, BadgeCheck, ExternalLink } from "lucide-react";

export function TrustBadges({ compact = false }: { compact?: boolean }) {
  if (compact) {
    return (
      <div className="inline-flex items-center gap-1 rounded-full bg-success/10 px-2 py-0.5 text-[10px] font-semibold text-success">
        <ShieldCheck className="h-3 w-3" /> Seguro
      </div>
    );
  }
  const items = [
    { icon: ShieldCheck, label: "Compra segura", desc: "Conexão criptografada" },
    { icon: BadgeCheck, label: "Loja verificada", desc: "Parceiro oficial" },
    { icon: ExternalLink, label: "Redirecionamento oficial", desc: "Você compra direto na loja" },
  ];
  return (
    <div className="grid grid-cols-3 gap-2">
      {items.map(({ icon: Icon, label, desc }) => (
        <div
          key={label}
          className="flex flex-col items-center gap-1 rounded-2xl border border-border bg-card p-3 text-center"
        >
          <Icon className="h-5 w-5 text-success" />
          <p className="text-[11px] font-semibold leading-tight">{label}</p>
          <p className="text-[10px] leading-tight text-muted-foreground">{desc}</p>
        </div>
      ))}
    </div>
  );
}
