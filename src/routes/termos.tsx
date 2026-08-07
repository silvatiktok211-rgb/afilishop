import { createFileRoute, Link } from "@tanstack/react-router";
import { ArrowLeft, Shield, Lock, UserCheck, Scale, AlertTriangle } from "lucide-react";
import { Button } from "@/components/ui/button";

export const Route = createFileRoute("/termos")({
  head: () => {
    const url = "https://afilishop.lovable.app/termos";
    const title = "Termos de Uso — AfiliShop";
    const desc = "Termos e condições de uso da AfiliShop: regras da vitrine de afiliados, contas de usuário, vídeos, lives e links de compra.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
    };
  },

  component: TermsPage,
});

function TermsPage() {
  return (
    <div className="min-h-screen bg-background">
      <div className="sticky top-0 z-10 border-b bg-background/80 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-2xl items-center px-4">
          <Button asChild variant="ghost" size="icon" className="mr-2">
            <Link to="/"><ArrowLeft className="h-5 w-5" /></Link>
          </Button>
          <h1 className="text-lg font-bold">Termos de Uso</h1>
        </div>
      </div>

      <div className="mx-auto max-w-2xl px-6 py-8 pb-24 space-y-8">
        <section>
          <div className="flex items-center gap-2 mb-3">
            <Shield className="h-5 w-5 text-primary" />
            <h2 className="text-xl font-bold">1. Aceitação dos Termos</h2>
          </div>
          <p className="text-muted-foreground leading-relaxed">
            Ao acessar e usar o AfiliShop, você concorda em cumprir estes termos. Se você não concordar, por favor, não utilize o serviço. Este aplicativo atua como um agregador de ofertas de terceiros.
          </p>
        </section>

        <section>
          <div className="flex items-center gap-2 mb-3">
            <UserCheck className="h-5 w-5 text-primary" />
            <h2 className="text-xl font-bold">2. Responsabilidade do Usuário</h2>
          </div>
          <p className="text-muted-foreground leading-relaxed">
            Você é responsável por manter a confidencialidade de sua conta e senha. O AfiliShop proíbe o uso do aplicativo para atividades ilegais ou fraudulentas. O conteúdo gerado pelo usuário (comentários) deve ser respeitoso e livre de discurso de ódio.
          </p>
        </section>

        <section>
          <div className="flex items-center gap-2 mb-3">
            <AlertTriangle className="h-5 w-5 text-primary" />
            <h2 className="text-xl font-bold">3. Links de Terceiros e Afiliados</h2>
          </div>
          <p className="text-muted-foreground leading-relaxed">
            Nosso aplicativo contém links para sites de e-commerce externos. Não somos responsáveis pelo conteúdo, políticas de privacidade ou práticas desses sites. Ao clicar em uma oferta, você será redirecionado e estará sujeito aos termos da loja de destino. Podemos receber uma comissão por compras realizadas através destes links.
          </p>
        </section>

        <section>
          <div className="flex items-center gap-2 mb-3">
            <Lock className="h-5 w-5 text-primary" />
            <h2 className="text-xl font-bold">4. Privacidade de Dados</h2>
          </div>
          <p className="text-muted-foreground leading-relaxed">
            Coletamos dados básicos como nome e email para personalização da experiência. Seus dados não são vendidos a terceiros. Você pode excluir sua conta a qualquer momento nas configurações.
          </p>
        </section>

        <section>
          <div className="flex items-center gap-2 mb-3">
            <Scale className="h-5 w-5 text-primary" />
            <h2 className="text-xl font-bold">5. Limitação de Responsabilidade</h2>
          </div>
          <p className="text-muted-foreground leading-relaxed">
            O AfiliShop não garante que os preços exibidos estejam sempre atualizados, pois dependem de fontes externas. Não nos responsabilizamos por perdas decorrentes de compras em sites de terceiros.
          </p>
        </section>

        <div className="pt-8 border-t text-center text-xs text-muted-foreground">
          Última atualização: 9 de Maio de 2026
        </div>
      </div>
    </div>
  );
}