import { useEffect, useRef, type FormEvent } from "react";
import { Link } from "@tanstack/react-router";
import { Loader2, Search, Sparkles, X } from "lucide-react";
import { Input } from "@/components/ui/input";
import type { VideoCreatorResult } from "@/lib/video-search";

type VideoSearchPanelProps = {
  open: boolean;
  query: string;
  activeQuery: string;
  searching: boolean;
  resultCount: number;
  creators: VideoCreatorResult[];
  semantic: boolean;
  error: string | null;
  onQueryChange: (value: string) => void;
  onSearch: () => void;
  onOpen: () => void;
  onClose: () => void;
  onClear: () => void;
};

export function VideoSearchPanel({
  open,
  query,
  activeQuery,
  searching,
  resultCount,
  creators,
  semantic,
  error,
  onQueryChange,
  onSearch,
  onOpen,
  onClose,
  onClear,
}: VideoSearchPanelProps) {
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (open) inputRef.current?.focus();
  }, [open]);

  if (!open && activeQuery) {
    return (
      <div className="absolute inset-x-0 top-[calc(48px+env(safe-area-inset-top))] z-50 flex justify-center px-4 pt-2">
        <div className="flex max-w-full items-center gap-1 rounded-full border border-white/15 bg-black/90 py-1 pl-3 text-white shadow-lg backdrop-blur-xl">
          <button type="button" onClick={onOpen} className="flex min-w-0 items-center gap-2 text-xs">
            <Search className="h-3.5 w-3.5 shrink-0" />
            <span className="max-w-48 truncate font-semibold">{activeQuery}</span>
            <span className="shrink-0 text-white/55">{resultCount}</span>
          </button>
          <button type="button" onClick={onClear} aria-label="Limpar pesquisa" className="grid h-7 w-7 place-items-center rounded-full hover:bg-white/10">
            <X className="h-4 w-4" />
          </button>
        </div>
      </div>
    );
  }

  if (!open) return null;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSearch();
  };

  return (
    <section
      aria-label="Pesquisa na aba de vídeos"
      className="absolute inset-x-0 top-[calc(48px+env(safe-area-inset-top))] z-50 border-b border-white/10 bg-black/95 px-3 pb-3 pt-2 text-white shadow-2xl backdrop-blur-xl"
    >
      <form onSubmit={submit} className="mx-auto flex max-w-2xl items-center gap-2">
        <div className="relative min-w-0 flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-white/50" />
          <Input
            ref={inputRef}
            value={query}
            onChange={(event) => onQueryChange(event.target.value)}
            maxLength={120}
            placeholder="Busque futebol, ciência, tecnologia..."
            aria-label="Assunto do vídeo"
            className="h-11 rounded-full border-white/15 bg-white/10 pl-10 pr-3 text-white placeholder:text-white/45 focus-visible:ring-white/40"
          />
        </div>
        <button
          type="submit"
          disabled={searching || query.trim().length < 2}
          className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-primary text-primary-foreground transition-opacity disabled:opacity-45"
          aria-label="Buscar vídeos"
        >
          {searching ? <Loader2 className="h-5 w-5 animate-spin" /> : <Search className="h-5 w-5" />}
        </button>
        <button type="button" onClick={onClose} aria-label="Fechar pesquisa" className="grid h-10 w-8 shrink-0 place-items-center text-white/65 hover:text-white">
          <X className="h-5 w-5" />
        </button>
      </form>

      {error && <p role="alert" className="mx-auto mt-2 max-w-2xl text-xs text-destructive">{error}</p>}
      {!error && activeQuery && (
        <div className="mx-auto mt-2 flex max-w-2xl items-center gap-1.5 text-xs text-white/55">
          <Sparkles className="h-3.5 w-3.5 text-primary" />
          <span>
            {semantic
              ? `${resultCount} vídeos relacionados a “${activeQuery}”, por significado e palavras.`
              : `${resultCount} resultados por palavras; a busca por significado está temporariamente indisponível.`}
          </span>
        </div>
      )}

      {creators.length > 0 && (
        <div className="mx-auto mt-3 max-w-2xl">
          <p className="mb-2 text-[11px] font-semibold uppercase tracking-wide text-white/45">Criadores sobre este assunto</p>
          <div className="flex gap-2 overflow-x-auto pb-1 scrollbar-hide">
            {creators.map((creator) => (
              <Link
                key={creator.id}
                to="/perfil/$userId"
                params={{ userId: creator.id }}
                className="flex shrink-0 items-center gap-2 rounded-full border border-white/10 bg-white/5 py-1.5 pl-1.5 pr-3 text-xs hover:bg-white/10"
              >
                {creator.avatar_url ? (
                  <img src={creator.avatar_url} alt="" className="h-7 w-7 rounded-full object-cover" />
                ) : (
                  <span className="grid h-7 w-7 place-items-center rounded-full bg-white/10 font-bold">
                    {(creator.display_name ?? "C").charAt(0).toUpperCase()}
                  </span>
                )}
                <span className="max-w-28 truncate">{creator.display_name ?? "Criador"}</span>
                <span className="text-white/40">{creator.videoCount}</span>
              </Link>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
