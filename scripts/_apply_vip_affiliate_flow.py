from pathlib import Path

p = Path("src/components/vip/VipAssistant.tsx")
s = p.read_text()

if "affiliateModalOpen" in s:
    print("Affiliate modal already applied.")
    raise SystemExit(0)

replacements = [
    (
        '  const [affiliate, setAffiliate] = useState("");\n  const [stage, setStage] = useState<Stage>("greeting");',
        '  const [affiliate, setAffiliate] = useState("");\n  const [affiliateModalOpen, setAffiliateModalOpen] = useState(false);\n  const [stage, setStage] = useState<Stage>("greeting");',
    ),
    (
        '    setPendingId(null);\n    setAffiliate("");\n    setPhotoIdx(0);',
        '    setPendingId(null);\n    setAffiliate("");\n    setAffiliateModalOpen(false);\n    setPhotoIdx(0);',
    ),
    (
        '''  const onSelect = async (p: SearchResult) => {\n    const rememberedAffiliate = p.affiliate_url?.trim() || "";\n    if (rememberedAffiliate) setAffiliate(rememberedAffiliate);\n    setLoading(true);''',
        '''  const onSelect = async (p: SearchResult) => {\n    // O link usado para localizar o produto nunca é reutilizado como afiliado.\n    // Cada produto exige o link de afiliado informado pelo usuário.\n    setAffiliate("");\n    setAffiliateModalOpen(false);\n    setLoading(true);''',
    ),
    (
        '''      const r: any = await chat({ data: { stage: "ask_affiliate" } });\n      pushAssistant(\n        rememberedAffiliate\n          ? "Link de afiliado reconhecido automaticamente. Confira os dados e valide para publicar."\n          : r?.message || "Carreguei os dados do produto. Confira abaixo e cole o link de afiliado.",\n      );\n      setStage("ask_affiliate");''',
        '''      await chat({ data: { stage: "ask_affiliate" } }).catch(() => null);\n      pushAssistant("Produto selecionado. Agora informe o link de afiliado deste produto para continuar.");\n      setStage("ask_affiliate");\n      setAffiliateModalOpen(true);''',
    ),
    (
        '      setChecklist({ found: true, category: true, prepared: Boolean(detail), ready: true });\n      const r: any = await chat({ data: { stage: "ready_to_publish" } });',
        '      setChecklist({ found: true, category: true, prepared: Boolean(detail), ready: true });\n      setAffiliateModalOpen(false);\n      const r: any = await chat({ data: { stage: "ready_to_publish" } });',
    ),
    (
        '''      const r: any = await chat({ data: { stage: "published" } });\n      pushAssistant(r?.message || `🚀 Publicado no slot ${res.slot}!`);\n      toast.success("Produto publicado na Home e na categoria correta!");''',
        '''      await chat({ data: { stage: "published" } }).catch(() => null);\n      pushAssistant(`🚀 Publicado no slot ${res.slot} do seu plano. O produto já está na Home e o botão Comprar usa o seu link de afiliado.`);\n      toast.success("Produto publicado na Home com seu link de afiliado!");''',
    ),
    (
        '      setDetail(null);\n      setAffiliate("");\n      setChecklist({ found: false, category: false, prepared: false, ready: false });',
        '      setDetail(null);\n      setAffiliate("");\n      setAffiliateModalOpen(false);\n      setChecklist({ found: false, category: false, prepared: false, ready: false });',
    ),
    (
        '        const steps = ["Buscar", "Selecionar", "Validar link", "Publicar"];',
        '        const steps = ["Buscar", "Selecionar", "Link afiliado", "Publicar"];',
    ),
]

for old, new in replacements:
    if old not in s:
        raise RuntimeError(f"Anchor missing: {old[:100]!r}")
    s = s.replace(old, new, 1)

marker = '      {/* Stepper compacto: Buscar → Selecionar → Validar link → Publicar */}'
if marker not in s:
    raise RuntimeError("Stepper marker missing")

modal = r'''
      {affiliateModalOpen && selectedProduct && pendingId && (
        <div className="fixed inset-0 z-[100] flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" aria-hidden="true" />
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="vip-affiliate-title"
            className="relative z-10 w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl bg-white p-4 sm:p-5 shadow-2xl max-h-[90vh] overflow-y-auto"
          >
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-zinc-200 sm:hidden" />
            <div className="flex items-start gap-3">
              <div className="h-11 w-11 shrink-0 overflow-hidden rounded-xl border border-zinc-100 bg-white">
                {selectedProduct.thumbnail ? (
                  <img src={selectedProduct.thumbnail} alt="" className="h-full w-full object-contain p-1" />
                ) : (
                  <div className="flex h-full w-full items-center justify-center text-zinc-300"><ImageIcon className="h-5 w-5" /></div>
                )}
              </div>
              <div className="min-w-0 flex-1">
                <p id="vip-affiliate-title" className="text-base font-black text-zinc-900">Adicione seu link de afiliado</p>
                <p className="mt-0.5 text-xs leading-relaxed text-zinc-500">
                  Este link será usado no botão Comprar deste produto na Home.
                </p>
              </div>
            </div>

            <div className="mt-3 rounded-2xl border border-orange-100 bg-orange-50/60 p-3">
              <p className="text-xs font-semibold text-zinc-800 line-clamp-2 break-words [overflow-wrap:anywhere]">
                {detail?.title || selectedProduct.title}
              </p>
              {(detail?.price ?? selectedProduct.price ?? 0) > 0 && (
                <p className="mt-1 text-sm font-black text-[#FF6B00]">{brl(detail?.price ?? selectedProduct.price ?? 0)}</p>
              )}
            </div>

            <div className="mt-4 space-y-2">
              <label htmlFor="vip-affiliate-link" className="text-[11px] font-bold uppercase tracking-wide text-zinc-500">
                Link de afiliado do produto
              </label>
              <div className="relative">
                <Link2 className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
                <input
                  id="vip-affiliate-link"
                  autoFocus
                  value={affiliate}
                  onChange={(e) => setAffiliate(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" && !loading && affiliate.trim().length >= 8) void onValidateAndReady();
                  }}
                  placeholder="Cole aqui seu link de afiliado"
                  className="h-12 w-full min-w-0 rounded-xl border border-zinc-200 bg-white pl-9 pr-24 text-sm focus:border-[#FF6B00] focus:outline-none"
                />
                <button
                  type="button"
                  onClick={pasteFromClipboard}
                  className="absolute right-1.5 top-1/2 inline-flex h-9 -translate-y-1/2 items-center gap-1 rounded-lg bg-zinc-100 px-3 text-xs font-semibold text-zinc-700 hover:bg-zinc-200"
                >
                  <Clipboard className="h-3.5 w-3.5" /> Colar
                </button>
              </div>
              <p className="flex items-start gap-1.5 text-[10px] leading-relaxed text-zinc-500">
                <ShieldCheck className="mt-0.5 h-3 w-3 shrink-0 text-emerald-500" />
                O link de compartilhamento usado na busca não substitui o seu link de afiliado.
              </p>
            </div>

            <div className="mt-4 grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={backToResults}
                disabled={loading}
                className="h-11 rounded-xl border border-zinc-200 bg-white text-xs font-bold text-zinc-700 hover:bg-zinc-50 disabled:opacity-50"
              >
                Escolher outro
              </button>
              <button
                type="button"
                onClick={onValidateAndReady}
                disabled={loading || affiliate.trim().length < 8}
                className="inline-flex h-11 items-center justify-center gap-2 rounded-xl bg-[#FF6B00] text-xs font-bold text-white shadow-md shadow-orange-500/20 hover:bg-orange-600 disabled:opacity-50"
              >
                {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <ShieldCheck className="h-4 w-4" />}
                Validar e continuar
              </button>
            </div>
          </div>
        </div>
      )}

'''

s = s.replace(marker, modal + marker, 1)

start_marker = '''          <div className="pt-1 space-y-2">\n            <p className="text-[11px] font-bold uppercase tracking-wide text-zinc-500">Link de afiliado</p>'''
start = s.find(start_marker)
if start == -1:
    raise RuntimeError("Inline affiliate section start missing")
end_marker = '''\n\n\n          {(stage === "validating" || stage === "ready" || stage === "publishing") && ('''
end = s.find(end_marker, start)
if end == -1:
    raise RuntimeError("Inline affiliate section end missing")

replacement = r'''          <div className="pt-1 space-y-2">
            {stage === "ask_affiliate" || stage === "validating" ? (
              <button
                type="button"
                onClick={() => setAffiliateModalOpen(true)}
                disabled={loading}
                className="w-full rounded-xl border border-orange-200 bg-orange-50 px-3 py-3 text-left transition hover:border-[#FF6B00] disabled:opacity-50"
              >
                <span className="flex items-center gap-2 text-xs font-bold text-zinc-800">
                  <Link2 className="h-4 w-4 text-[#FF6B00]" /> Informar link de afiliado
                </span>
                <span className="mt-1 block text-[10px] text-zinc-500">
                  Obrigatório para liberar a publicação e ativar o botão Comprar.
                </span>
              </button>
            ) : (
              <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-2.5">
                <p className="flex items-center gap-1.5 text-xs font-bold text-emerald-700">
                  <ShieldCheck className="h-4 w-4" /> Link de afiliado validado
                </p>
                <p className="mt-1 truncate text-[10px] text-emerald-700/80" title={affiliate}>{affiliate}</p>
              </div>
            )}
          </div>'''

s = s[:start] + replacement + s[end:]

old = '''          {stage === "ask_affiliate" || stage === "validating" ? (\n            <button\n              onClick={onValidateAndReady}\n              disabled={loading || affiliate.trim().length < 8}\n              className="w-full h-11 rounded-xl bg-[#FF6B00] hover:bg-orange-600 disabled:opacity-50 text-white font-bold text-sm inline-flex items-center justify-center gap-2 shadow-md shadow-orange-500/30"\n            >\n              {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <ShieldCheck className="h-4 w-4" />}\n              Validar link\n            </button>\n          ) : ('''
new = '''          {stage === "ask_affiliate" || stage === "validating" ? (\n            <button\n              type="button"\n              onClick={() => setAffiliateModalOpen(true)}\n              disabled={loading}\n              className="w-full h-11 rounded-xl bg-[#FF6B00] hover:bg-orange-600 disabled:opacity-50 text-white font-bold text-sm inline-flex items-center justify-center gap-2 shadow-md shadow-orange-500/30"\n            >\n              {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Link2 className="h-4 w-4" />}\n              Informar link de afiliado\n            </button>\n          ) : ('''
if old not in s:
    raise RuntimeError("Main affiliate action anchor missing")
s = s.replace(old, new, 1)

p.write_text(s)
print("VIP affiliate flow patch applied")
