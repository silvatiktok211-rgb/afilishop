import { useEffect, useRef, useState } from "react";
import { Clipboard, Link2, Loader2, ShieldCheck } from "lucide-react";
import { toast } from "sonner";
import { VipAssistant as VipAssistantLegacy } from "./VipAssistantLegacy";

const AFFILIATE_PLACEHOLDER = "Cole seu link de afiliado do Mercado Livre";

function findAffiliateInput() {
  if (typeof document === "undefined") return null;
  return document.querySelector<HTMLInputElement>(
    `input[placeholder="${AFFILIATE_PLACEHOLDER}"]`,
  );
}

function findActionButton(label: string) {
  if (typeof document === "undefined") return null;
  return Array.from(document.querySelectorAll<HTMLButtonElement>("button")).find((button) =>
    button.textContent?.trim().toLowerCase().includes(label.toLowerCase()),
  ) ?? null;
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

/**
 * Mantém o Assistente VIP já testado intacto e acrescenta apenas o Fluxo 2:
 * toda nova seleção abre uma caixa própria para o link de afiliado.
 *
 * O campo interno continua sendo a fonte de estado do componente legado; este
 * wrapper apenas o alimenta e dispara a validação existente. Depois de validado,
 * o campo interno fica somente leitura até a publicação/novo produto.
 */
export function VipAssistant() {
  const [open, setOpen] = useState(false);
  const [affiliate, setAffiliate] = useState("");
  const [validating, setValidating] = useState(false);
  const promptedInput = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (typeof document === "undefined") return;

    const sync = () => {
      const input = findAffiliateInput();
      const validateButton = findActionButton("Validar link");
      const publishButton = findActionButton("Publicar produto");

      if (!input) {
        promptedInput.current = null;
        setOpen(false);
        setValidating(false);
        return;
      }

      if (publishButton) {
        input.readOnly = true;
        setAffiliate(input.value);
        setOpen(false);
        setValidating(false);
        return;
      }

      input.readOnly = false;

      if (validateButton && promptedInput.current !== input) {
        promptedInput.current = input;
        // Nunca reaproveita o link de compartilhamento usado para localizar o produto.
        setReactInputValue(input, "");
        setAffiliate("");
        setOpen(true);
      }
    };

    const observer = new MutationObserver(sync);
    observer.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ["disabled", "readonly"],
    });
    sync();

    return () => observer.disconnect();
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
    findActionButton("Voltar aos resultados")?.click();
    setOpen(false);
    setAffiliate("");
    promptedInput.current = null;
  };

  const validateAndContinue = () => {
    const value = affiliate.trim();
    const input = findAffiliateInput();
    const validateButton = findActionButton("Validar link");

    if (!input || !validateButton) {
      toast.error("Selecione o produto novamente.");
      setOpen(false);
      return;
    }
    if (value.length < 8) {
      toast.error("Cole o link de afiliado do produto.");
      return;
    }

    setReactInputValue(input, value);
    setValidating(true);

    // Dá um ciclo ao React para atualizar o estado controlado antes da validação.
    window.setTimeout(() => {
      findActionButton("Validar link")?.click();
      window.setTimeout(() => {
        // Em sucesso, o MutationObserver encontra "Publicar produto" e fecha.
        // Em erro, mantém a caixa aberta para o usuário corrigir o link.
        if (!findActionButton("Publicar produto")) setValidating(false);
      }, 900);
    }, 80);
  };

  return (
    <>
      <VipAssistantLegacy />

      {open && (
        <div className="fixed inset-0 z-[120] flex items-end justify-center sm:items-center sm:p-4">
          <div className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" aria-hidden="true" />
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="vip-affiliate-modal-title"
            className="relative z-10 w-full max-w-md rounded-t-3xl bg-white p-4 shadow-2xl sm:rounded-3xl sm:p-5"
          >
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-zinc-200 sm:hidden" />

            <div className="flex items-start gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-orange-50 text-[#FF6B00]">
                <Link2 className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <h3 id="vip-affiliate-modal-title" className="text-base font-black text-zinc-900">
                  Link de afiliado do produto
                </h3>
                <p className="mt-1 text-xs leading-relaxed text-zinc-500">
                  Cole o link de afiliado do produto que você acabou de escolher. Ele será usado no botão Comprar da Home.
                </p>
              </div>
            </div>

            <div className="mt-4">
              <label htmlFor="vip-affiliate-modal-input" className="text-[11px] font-bold uppercase tracking-wide text-zinc-500">
                Seu link de afiliado
              </label>
              <div className="relative mt-1.5">
                <Link2 className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
                <input
                  id="vip-affiliate-modal-input"
                  autoFocus
                  value={affiliate}
                  onChange={(event) => setAffiliate(event.target.value)}
                  onKeyDown={(event) => {
                    if (event.key === "Enter" && !validating) validateAndContinue();
                  }}
                  placeholder="Cole aqui o link de afiliado"
                  className="h-12 w-full min-w-0 rounded-xl border border-zinc-200 bg-white pl-9 pr-24 text-sm outline-none focus:border-[#FF6B00]"
                />
                <button
                  type="button"
                  onClick={paste}
                  disabled={validating}
                  className="absolute right-1.5 top-1/2 inline-flex h-9 -translate-y-1/2 items-center gap-1 rounded-lg bg-zinc-100 px-3 text-xs font-semibold text-zinc-700 hover:bg-zinc-200 disabled:opacity-50"
                >
                  <Clipboard className="h-3.5 w-3.5" /> Colar
                </button>
              </div>
              <p className="mt-2 flex items-start gap-1.5 text-[10px] leading-relaxed text-zinc-500">
                <ShieldCheck className="mt-0.5 h-3 w-3 shrink-0 text-emerald-500" />
                O link usado para buscar/compartilhar o produto é separado. Aqui deve entrar o seu link de afiliado.
              </p>
            </div>

            <div className="mt-4 grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={chooseAnother}
                disabled={validating}
                className="h-11 rounded-xl border border-zinc-200 bg-white text-xs font-bold text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
              >
                Escolher outro
              </button>
              <button
                type="button"
                onClick={validateAndContinue}
                disabled={validating || affiliate.trim().length < 8}
                className="inline-flex h-11 items-center justify-center gap-2 rounded-xl bg-[#FF6B00] text-xs font-bold text-white shadow-md shadow-orange-500/20 hover:bg-orange-600 disabled:opacity-50"
              >
                {validating ? <Loader2 className="h-4 w-4 animate-spin" /> : <ShieldCheck className="h-4 w-4" />}
                Validar e continuar
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
