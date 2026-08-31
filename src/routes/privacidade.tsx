import { createFileRoute, Link } from "@tanstack/react-router";
import { LockKeyhole, ShieldCheck } from "lucide-react";
import type { ReactNode } from "react";

// @ts-expect-error The TanStack/Vite build regenerates routeTree.gen.ts after
// discovering this new literal route; the standalone TypeScript check runs first.
export const Route = createFileRoute("/privacidade")({ component: PrivacyPage });

function PrivacyPage() {
  return (
    <main className="min-h-screen bg-background px-4 py-10 text-foreground">
      <article className="mx-auto max-w-3xl space-y-7 rounded-3xl border border-border bg-card p-6 shadow-sm sm:p-10">
        <header className="space-y-3">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-primary/10 text-primary"><ShieldCheck /></div>
          <h1 className="text-3xl font-black">Política de Privacidade da AfiliShop</h1>
          <p className="text-sm text-muted-foreground">Última atualização: 29 de agosto de 2026</p>
        </header>

        <Policy title="Dados que usamos">
          Dados de conta e perfil, publicações, comentários, favoritos, mensagens, assinatura, interações e informações técnicas necessárias para segurança, sincronização e notificações.
        </Policy>
        <Policy title="Como usamos os dados">
          Para autenticar a conta, sincronizar site e aplicativo, exibir conteúdo, processar benefícios VIP, permitir recursos sociais, prevenir abuso e melhorar a AfiliShop. Não vendemos dados pessoais.
        </Policy>
        <Policy title="Serviços e terceiros">
          A autenticação e os dados são operados pelo mesmo Supabase do site. Google participa somente do login escolhido pelo usuário. Lojas externas recebem o acesso apenas quando uma oferta é aberta.
        </Policy>
        <Policy title="Seus controles">
          No aplicativo, acesse Configurações e privacidade para controlar notificações, status de atividade, contas bloqueadas, perfil, senha e exclusão da conta.
        </Policy>
        <Policy title="Retenção e exclusão">
          Mantemos os dados enquanto a conta estiver ativa ou quando necessários para segurança e obrigações legais. Você pode excluir sua conta no aplicativo ou pela página externa de exclusão.
        </Policy>

        <div className="rounded-2xl bg-muted p-5">
          <LockKeyhole className="mb-2 h-5 w-5 text-primary" />
          <p className="text-sm text-muted-foreground">Quer remover sua conta e os dados vinculados?</p>
          <Link to={"/excluir-conta" as never} className="mt-3 inline-flex rounded-full bg-primary px-5 py-2.5 text-sm font-bold text-primary-foreground">Solicitar exclusão da conta</Link>
        </div>
        <Link to="/" className="inline-flex text-sm font-bold text-primary">Voltar para a AfiliShop</Link>
      </article>
    </main>
  );
}

function Policy({ title, children }: { title: string; children: ReactNode }) {
  return <section className="space-y-2"><h2 className="text-lg font-bold">{title}</h2><p className="leading-relaxed text-muted-foreground">{children}</p></section>;
}
