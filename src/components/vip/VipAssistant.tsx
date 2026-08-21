import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Clipboard, Link2, Loader2, ShieldCheck, ShoppingBag } from "lucide-react";
import { toast } from "sonner";
import { VipAssistant as VipAssistantLegacy } from "./VipAssistantLegacy";

const AFFILIATE_PLACEHOLDER = "Cole seu link de afiliado do Mercado Livre";

type FlowPhase = "idle" | "affiliate" | "validating" | "publishing" | "publish_error";

type LegacyFlow = {
  input: HTMLInputElement;
  panel: HTMLDivElement;
  root: HTMLElement;
  chat: HTMLElement;
};

function findLegacyFlow(): LegacyFlow | null {
  if (typeof document === "undefined") return null;

  const input = document.querySelector<HTMLInputElement>(
    `input[placeholder="${AFFILIATE_PLACEHOLDER}"]`,
  );
  if (!input) return null;

  const panel = input.closest<HTMLDivElement>("div.p-4.border-t");
  const root = panel?.parentElement as HTMLElement | null;
  if (!panel || !root) return null;

  const chat = Array.from(root.children).find((element) => {
    const className = (element as HTMLElement).className;
    return (
      typeof className === "string" &&
      className.includes("max-h-[420px]") &&
      className.includes("overflow-y-auto")
    );
  }) as HTMLElement | undefined;

  if (!chat) return null;
  return { input, panel, root, chat };
}

function findActionButton(root: HTMLElement | null, label: string) {
  if (!root) return null;
  return (
    Array.from(root.querySelectorAll<HTMLButtonElement>("button")).find((button) =>
      button.textContent?.trim().toLowerCase().includes(label.toLowerCase()),
    ) ?? null
  );
}

function setReactInputValue(input: HTMLInputElement, value: string) {
  const setter = Object.getOwnPropertyDescriptor(
    HTMLInputElement.prototype,
    "value",
  )?.set;

  if (setter) setter.call(input, value);
  else input.value = value;

  input.dispatchEvent(new Event("input", { bubbles: true }));
  input.dispatchEvent(new Event("change", { bubbles: true }));
}

export function VipAssistant() {
  const [phase, setPhase] = useState<FlowPhase>("idle");
  const [affiliate, setAffiliate] = useState("");
  const [portalTarget, setPortalTarget] = useState<HTMLElement | null>(null);

  const phaseRef = useRef<FlowPhase>("idle");
  const legacyInputRef = useRef<HTMLInputElement | null>(null);
  const legacyPanelRef = useRef<HTMLDivElement | null>(null);
  const rootRef = useRef<HTMLElement | null>(null);
  const promptedInputRef = useRef<HTMLInputElement | null>(null);
  const publishStartedRef = useRef(false);
  const navigatingRef = useRef(false);

  const updatePhase = (next: FlowPhase) => {
    phaseRef.current = next;
    setPhase(next);
  };

  const scrollChatToBottom = (chat: HTMLElement) => {
    window.requestAnimationFrame(() => {
      chat.scrollTo({ top: chat.scrollHeight, behavior: "smooth" });
    });
  };

  const goHomeAfterSuccess = () => {
    if (navigatingRef.current) return;
    navigatingRef.current = true;
    toast.success("Produto publicado na Home com seu link de afiliado!");
    window.setTimeout(() => window.location.assign("/"), 180);
  };

  const watchPublishResult = (root: HTMLElement) => {
    window.setTimeout(() => {
      if (navigatingRef.current) return;
      if (root.textContent?.includes("Publicado no slot")) {
        goHomeAfterSuccess();
        return;
      }

      const publishButton = findActionButton(root, "Publicar produto");
      if (publishButton && !publishButton.disabled) {
        publishStartedRef.current = false;
        updatePhase("publish_error");
      }
    }, 6500);
  };

  const publishNow = () => {
    const root = rootRef.current;
    const publishButton = findActionButton(root, "Publicar produto");
    if (!root || !publishButton || publishButton.disabled) return;

    publishStartedRef.current = true;
    updatePhase("publishing");
    window.setTimeout(() => publishButton.click(), 60);
    watchPublishResult(root);
  };

  useEffect(() => {
    if (typeof document === "undefined") return;

    const sync = () => {
      const knownRoot = rootRef.current;
      if (knownRoot?.textContent?.includes("Publicado no slot")) {
        goHomeAfterSuccess();
        return;
      }

      const flow = findLegacyFlow();
      if (!flow) return;

      legacyInputRef.current = flow.input;
      legacyPanelRef.current = flow.panel;
      rootRef.current = flow.root;
      setPortalTarget((current) => (current === flow.chat ? current : flow.chat));

      // A etapa antiga continua montada apenas para manter o estado e as funções
      // já testadas. Visualmente ela some e a interação acontece dentro do chat.
      flow.panel.style.display = "none";

      const validateButton = findActionButton(flow.root, "Validar link");
      const publishButton = findActionButton(flow.root, "Publicar produto");

      if (publishButton && !publishStartedRef.current) {
        publishStartedRef.current = true;
        updatePhase("publishing");
        window.setTimeout(() => publishButton.click(), 60);
        watchPublishResult(flow.root);
        return;
      }

      if (validateButton && promptedInputRef.current !== flow.input) {
        promptedInputRef.current = flow.input;
        publishStartedRef.current = false;
        setReactInputValue(flow.input, "");
        setAffiliate("");
        updatePhase("affiliate");
        scrollChatToBottom(flow.chat);
      }
    };

    const observer = new MutationObserver(sync);
    observer.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ["disabled", "class"],
    });
    sync();

    return () => {
      observer.disconnect();
      if (legacyPanelRef.current) legacyPanelRef.current.style.removeProperty("display");
    };
    // O observer acompanha o DOM do componente legado; os refs evitam recriá-lo.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const paste = async () => {
    try {
      const text = (await navigator.clipboard.readText()).trim();
      if (text) setAffiliate(text);
    } catch {
      toast.info("Cole o link manualmente.");
    }
  };

  const chooseAnother = () => {
    const root = rootRef.current;
    findActionButton(root, "Voltar aos resultados")?.click();
    setAffiliate("");
    promptedInputRef.current = null;
    publishStartedRef.current = false;
    updatePhase("idle");
  };

  const validateAndPublish = () => {
    const value = affiliate.trim();
    const input = legacyInputRef.current;
    const root = rootRef.current;
    const validateButton = findActionButton(root, "Validar link");

    if (!input || !root || !validateButton) {
      toast.error("Selecione o produto novamente.");
      return;
    }
    if (value.length < 8) {
      toast.error("Cole o link de afiliado deste produto.");
      return;
    }

    setReactInputValue(input, value);
    updatePhase("validating");

    window.setTimeout(() => {
      findActionButton(root, "Validar link")?.click();

      // Se a validação falhar, o botão de validar volta a ficar disponível.
      window.setTimeout(() => {
        if (phaseRef.current !== "validating") return;
        const publishButton = findActionButton(root, "Publicar produto");
        const currentValidateButton = findActionButton(root, "Validar link");
        if (!publishButton && currentValidateButton && !currentValidateButton.disabled) {
          updatePhase("affiliate");
          scrollChatToBottom(portalTarget || root);
        }
      }, 3500);
    }, 80);
  };

  const inlineFlow =
    portalTarget && phase !== "idle"
      ? createPortal(
          <div className="flex items-end gap-2" data-vip-affiliate-flow="inline-chat">
            <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-orange-100 text-[#FF6B00]">
              <Link2 className="h-3.5 w-3.5" />
            </div>

            <div className="min-w-0 max-w-[88%] flex-1 rounded-2xl rounded-bl-sm border border-orange-100 bg-white px-3 py-3 shadow-sm">
              {phase === "publishing" ? (
                <div className="flex items-center gap-2 py-1 text-sm font-semibold text-zinc-700">
                  <Loader2 className="h-4 w-4 animate-spin text-[#FF6B00]" />
                  Publicando o produto na Home no slot do seu plano...
                </div>
              ) : phase === "publish_error" ? (
                <div className="space-y-2">
                  <p className="text-sm font-bold text-zinc-900">Não consegui concluir a publicação.</p>
                  <p className="text-xs text-zinc-500">A mensagem acima mostra o motivo. Você pode tentar novamente.</p>
                  <button
                    type="button"
                    onClick={publishNow}
                    className="inline-flex h-9 items-center justify-center gap-1.5 rounded-xl bg-[#FF6B00] px-4 text-xs font-bold text-white hover:bg-orange-600"
                  >
                    <ShoppingBag className="h-3.5 w-3.5" /> Tentar publicar novamente
                  </button>
                </div>
              ) : (
                <>
                  <p className="text-sm font-black text-zinc-900">Agora cole seu link de afiliado</p>
                  <p className="mt-1 text-[11px] leading-relaxed text-zinc-500">
                    Esse link ficará embutido no botão Comprar do produto na Home.
                  </p>

                  <div className="relative mt-3">
                    <Link2 className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
                    <input
                      autoFocus
                      value={affiliate}
                      onChange={(event) => setAffiliate(event.target.value)}
                      onKeyDown={(event) => {
                        if (event.key === "Enter" && phase === "affiliate") validateAndPublish();
                      }}
                      disabled={phase === "validating"}
                      placeholder="Cole aqui o seu link de afiliado"
                      className="h-11 w-full rounded-xl border border-zinc-200 bg-white pl-9 pr-20 text-xs outline-none focus:border-[#FF6B00] disabled:bg-zinc-50"
                    />
                    <button
                      type="button"
                      onClick={paste}
                      disabled={phase === "validating"}
                      className="absolute right-1.5 top-1/2 inline-flex h-8 -translate-y-1/2 items-center gap-1 rounded-lg bg-zinc-100 px-2.5 text-[11px] font-semibold text-zinc-700 hover:bg-zinc-200 disabled:opacity-50"
                    >
                      <Clipboard className="h-3.5 w-3.5" /> Colar
                    </button>
                  </div>

                  <div className="mt-2 flex items-start gap-1.5 text-[10px] leading-relaxed text-zinc-500">
                    <ShieldCheck className="mt-0.5 h-3 w-3 shrink-0 text-emerald-500" />
                    O link da busca não é reutilizado. Aqui entra somente o seu link de afiliado.
                  </div>

                  <div className="mt-3 flex gap-2">
                    <button
                      type="button"
                      onClick={chooseAnother}
                      disabled={phase === "validating"}
                      className="h-9 rounded-xl border border-zinc-200 bg-white px-3 text-[11px] font-bold text-zinc-600 hover:bg-zinc-50 disabled:opacity-50"
                    >
                      Escolher outro
                    </button>
                    <button
                      type="button"
                      onClick={validateAndPublish}
                      disabled={phase === "validating" || affiliate.trim().length < 8}
                      className="inline-flex h-9 flex-1 items-center justify-center gap-1.5 rounded-xl bg-[#FF6B00] px-3 text-[11px] font-bold text-white shadow-sm hover:bg-orange-600 disabled:opacity-50"
                    >
                      {phase === "validating" ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <ShoppingBag className="h-3.5 w-3.5" />
                      )}
                      {phase === "validating" ? "Validando..." : "Adicionar à Home"}
                    </button>
                  </div>
                </>
              )}
            </div>
          </div>,
          portalTarget,
        )
      : null;

  return (
    <>
      <VipAssistantLegacy />
      {inlineFlow}
    </>
  );
}
