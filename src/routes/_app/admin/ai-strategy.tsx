import { createFileRoute, Link } from "@tanstack/react-router";
import { useState, useRef, useEffect, useCallback } from "react";
import { useServerFn } from "@tanstack/react-start";
import {
  ArrowLeft,
  Send,
  Bot,
  Loader2,
  Sparkles,
  Zap,
  AlertCircle,
  Copy,
  Check,
  RotateCcw,
  Info,
} from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { aiStrategyChat } from "@/lib/server-functions";

export const Route = createFileRoute("/_app/admin/ai-strategy")({
  component: AIStrategyChamber,
});

type MessageRole = "user" | "gemini" | "groq";

type ChatMessage = {
  id: string;
  role: MessageRole;
  content: string;
  timestamp: Date;
  isError?: boolean;
  isLoading?: boolean;
};

type HistoryEntry = {
  role: "user" | "gemini" | "groq";
  content: string;
};

function CopyButton({ text }: { text: string }) {
  const [copied, setCopied] = useState(false);
  const handleCopy = async () => {
    await navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };
  return (
    <button
      onClick={handleCopy}
      className="opacity-0 group-hover:opacity-100 transition-opacity p-1 rounded hover:bg-white/10 text-current"
      title="Copiar"
    >
      {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
    </button>
  );
}

function MessageBubble({ msg }: { msg: ChatMessage }) {
  if (msg.role === "user") {
    return (
      <div className="flex justify-end mb-4">
        <div className="max-w-[80%] group">
          <div className="flex items-center justify-end gap-2 mb-1">
            <span className="text-xs text-muted-foreground">Stark</span>
            <div className="h-6 w-6 rounded-full bg-primary flex items-center justify-center text-primary-foreground text-xs font-bold">
              S
            </div>
          </div>
          <div className="bg-primary text-primary-foreground rounded-2xl rounded-tr-sm px-4 py-3 text-sm leading-relaxed shadow-md">
            <div className="flex items-start justify-between gap-2">
              <p className="whitespace-pre-wrap flex-1">{msg.content}</p>
              <CopyButton text={msg.content} />
            </div>
          </div>
          <p className="text-[10px] text-muted-foreground mt-1 text-right">
            {msg.timestamp.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" })}
          </p>
        </div>
      </div>
    );
  }

  const isGemini = msg.role === "gemini";
  const label = isGemini ? "Gemini" : "Groq";
  const Icon = isGemini ? Sparkles : Zap;
  const colorClass = isGemini
    ? "bg-gradient-to-br from-blue-50 to-indigo-50 dark:from-blue-950/30 dark:to-indigo-950/30 border-blue-200 dark:border-blue-800"
    : "bg-gradient-to-br from-orange-50 to-amber-50 dark:from-orange-950/30 dark:to-amber-950/30 border-orange-200 dark:border-orange-800";
  const iconColor = isGemini ? "text-blue-600 dark:text-blue-400" : "text-orange-600 dark:text-orange-400";
  const headerColor = isGemini
    ? "text-blue-700 dark:text-blue-300"
    : "text-orange-700 dark:text-orange-300";

  return (
    <div className="flex justify-start mb-4">
      <div className="max-w-[85%] group">
        <div className="flex items-center gap-2 mb-1">
          <div
            className={`h-6 w-6 rounded-full flex items-center justify-center ${
              isGemini ? "bg-blue-100 dark:bg-blue-900" : "bg-orange-100 dark:bg-orange-900"
            }`}
          >
            <Icon className={`h-3.5 w-3.5 ${iconColor}`} />
          </div>
          <span className={`text-xs font-semibold ${headerColor}`}>{label}</span>
        </div>
        <div
          className={`rounded-2xl rounded-tl-sm px-4 py-3 text-sm leading-relaxed border shadow-sm ${colorClass}`}
        >
          {msg.isLoading ? (
            <div className="flex items-center gap-2 text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              <span className="animate-pulse">Analisando e elaborando resposta...</span>
            </div>
          ) : msg.isError ? (
            <div className="flex items-start gap-2 text-destructive">
              <AlertCircle className="h-4 w-4 mt-0.5 shrink-0" />
              <p className="whitespace-pre-wrap">{msg.content}</p>
            </div>
          ) : (
            <div className="flex items-start justify-between gap-2">
              <p className="whitespace-pre-wrap flex-1">{msg.content}</p>
              <CopyButton text={msg.content} />
            </div>
          )}
        </div>
        {!msg.isLoading && (
          <p className="text-[10px] text-muted-foreground mt-1">
            {msg.timestamp.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" })}
          </p>
        )}
      </div>
    </div>
  );
}

function AIStrategyChamber() {
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState("");
  const [isLoading, setIsLoading] = useState(false);
  const [history, setHistory] = useState<HistoryEntry[]>([]);
  const messagesEndRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const chatFn = useServerFn(aiStrategyChat);

  const scrollToBottom = useCallback(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, []);

  useEffect(() => {
    scrollToBottom();
  }, [messages, scrollToBottom]);

  const generateId = () => Math.random().toString(36).slice(2);

  const sendMessage = useCallback(async () => {
    const trimmed = input.trim();
    if (!trimmed || isLoading) return;

    const userMsg: ChatMessage = {
      id: generateId(),
      role: "user",
      content: trimmed,
      timestamp: new Date(),
    };

    // Add loading placeholders for both AIs
    const geminiLoadingId = generateId();
    const groqLoadingId = generateId();

    const geminiLoading: ChatMessage = {
      id: geminiLoadingId,
      role: "gemini",
      content: "",
      timestamp: new Date(),
      isLoading: true,
    };

    const groqLoading: ChatMessage = {
      id: groqLoadingId,
      role: "groq",
      content: "",
      timestamp: new Date(),
      isLoading: true,
    };

    setMessages((prev) => [...prev, userMsg, geminiLoading, groqLoading]);
    setInput("");
    setIsLoading(true);

    try {
      const result = await chatFn({
        data: {
          message: trimmed,
          history: history.slice(-10),
        },
      });

      const now = new Date();

      if (!result.ok) {
        setMessages((prev) =>
          prev.map((m) => {
            if (m.id === geminiLoadingId) {
              return { ...m, content: result.error || "Erro desconhecido", isLoading: false, isError: true };
            }
            if (m.id === groqLoadingId) {
              return { ...m, content: result.error || "Erro desconhecido", isLoading: false, isError: true };
            }
            return m;
          })
        );
        return;
      }

      const geminiContent = result.gemini.ok
        ? result.gemini.content
        : result.gemini.error || "Gemini não respondeu";
      const groqContent = result.groq.ok
        ? result.groq.content
        : result.groq.error || "Groq não respondeu";

      setMessages((prev) =>
        prev.map((m) => {
          if (m.id === geminiLoadingId) {
            return {
              ...m,
              content: geminiContent,
              timestamp: now,
              isLoading: false,
              isError: !result.gemini.ok,
            };
          }
          if (m.id === groqLoadingId) {
            return {
              ...m,
              content: groqContent,
              timestamp: now,
              isLoading: false,
              isError: !result.groq.ok,
            };
          }
          return m;
        })
      );

      // Update history for context
      setHistory((prev) => [
        ...prev,
        { role: "user", content: trimmed },
        ...(result.gemini.ok && result.gemini.content
          ? [{ role: "gemini" as const, content: result.gemini.content }]
          : []),
        ...(result.groq.ok && result.groq.content
          ? [{ role: "groq" as const, content: result.groq.content }]
          : []),
      ]);
    } catch (e: any) {
      const errMsg = e?.message || "Erro de conexão. Verifique as chaves de API nas Configurações.";
      setMessages((prev) =>
        prev.map((m) => {
          if (m.id === geminiLoadingId || m.id === groqLoadingId) {
            return { ...m, content: errMsg, isLoading: false, isError: true };
          }
          return m;
        })
      );
      toast.error(errMsg);
    } finally {
      setIsLoading(false);
    }
  }, [input, isLoading, history, chatFn]);

  const handleKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      sendMessage();
    }
  };

  const clearChat = () => {
    setMessages([]);
    setHistory([]);
    toast.success("Conversa reiniciada");
  };

  const WELCOME_PROMPTS = [
    "Analise as melhores estratégias de marketing de afiliados para o Mercado Livre em 2025",
    "Quais produtos têm maior potencial de conversão para afiliados no Brasil agora?",
    "Como posso otimizar minha loja de afiliados para aumentar as vendas?",
    "Debate: devo focar em produtos de alto ticket ou volume alto com margem menor?",
  ];

  return (
    <div className="flex flex-col h-[calc(100vh-4rem)] max-h-screen">
      {/* Header */}
      <div className="flex items-center justify-between px-4 py-3 border-b bg-card/80 backdrop-blur-sm shrink-0">
        <div className="flex items-center gap-3">
          <Button asChild variant="ghost" size="icon" className="shrink-0">
            <Link to="/admin">
              <ArrowLeft className="h-4 w-4" />
            </Link>
          </Button>
          <div>
            <h1 className="text-lg font-display font-bold flex items-center gap-2">
              <Bot className="h-5 w-5 text-primary" />
              AI Strategy Chamber
            </h1>
            <p className="text-xs text-muted-foreground">
              Gemini + Groq trabalhando juntos para Stark
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <div className="hidden sm:flex items-center gap-3 mr-2">
            <div className="flex items-center gap-1.5 text-xs text-blue-600 dark:text-blue-400 font-medium">
              <div className="h-2 w-2 rounded-full bg-blue-500 animate-pulse" />
              <Sparkles className="h-3.5 w-3.5" />
              Gemini
            </div>
            <div className="flex items-center gap-1.5 text-xs text-orange-600 dark:text-orange-400 font-medium">
              <div className="h-2 w-2 rounded-full bg-orange-500 animate-pulse" />
              <Zap className="h-3.5 w-3.5" />
              Groq
            </div>
          </div>
          {messages.length > 0 && (
            <Button variant="ghost" size="sm" onClick={clearChat} className="text-muted-foreground">
              <RotateCcw className="h-4 w-4 mr-1.5" />
              Limpar
            </Button>
          )}
        </div>
      </div>

      {/* Messages Area */}
      <div className="flex-1 overflow-y-auto px-4 py-4 space-y-1">
        {messages.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-center px-4 gap-6">
            {/* Welcome */}
            <div className="space-y-2">
              <div className="flex items-center justify-center gap-3">
                <div className="h-12 w-12 rounded-2xl bg-blue-100 dark:bg-blue-900/40 flex items-center justify-center">
                  <Sparkles className="h-6 w-6 text-blue-600 dark:text-blue-400" />
                </div>
                <div className="text-2xl font-bold text-muted-foreground">+</div>
                <div className="h-12 w-12 rounded-2xl bg-orange-100 dark:bg-orange-900/40 flex items-center justify-center">
                  <Zap className="h-6 w-6 text-orange-600 dark:text-orange-400" />
                </div>
              </div>
              <h2 className="text-xl font-display font-bold">Sala de Estratégia AI</h2>
              <p className="text-sm text-muted-foreground max-w-md">
                Envie uma mensagem e ambas as IAs responderão simultaneamente, colaborando para
                oferecer a melhor estratégia para Stark.
              </p>
            </div>

            {/* Info Banner */}
            <div className="flex items-start gap-2 bg-amber-50 dark:bg-amber-950/20 border border-amber-200 dark:border-amber-800 rounded-xl p-3 max-w-md text-left">
              <Info className="h-4 w-4 text-amber-600 dark:text-amber-400 mt-0.5 shrink-0" />
              <p className="text-xs text-amber-700 dark:text-amber-400">
                Certifique-se de que as chaves Gemini e Groq estão configuradas em{" "}
                <Link to="/admin/configuracoes" className="underline font-medium">
                  Admin → Configurações
                </Link>
                .
              </p>
            </div>

            {/* Quick Prompts */}
            <div className="w-full max-w-lg space-y-2">
              <p className="text-xs text-muted-foreground font-medium text-left">
                Sugestões de perguntas:
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {WELCOME_PROMPTS.map((prompt, i) => (
                  <button
                    key={i}
                    onClick={() => setInput(prompt)}
                    className="text-left text-xs p-3 rounded-xl border border-border hover:border-primary/50 hover:bg-primary/5 transition-all text-muted-foreground hover:text-foreground"
                  >
                    {prompt}
                  </button>
                ))}
              </div>
            </div>
          </div>
        ) : (
          <>
            {messages.map((msg) => (
              <MessageBubble key={msg.id} msg={msg} />
            ))}
            <div ref={messagesEndRef} />
          </>
        )}
      </div>

      {/* Input Area */}
      <div className="shrink-0 border-t bg-card/80 backdrop-blur-sm px-4 py-3">
        {/* AI Response Layout Legend */}
        {messages.length > 0 && (
          <div className="flex items-center gap-4 mb-2 text-[10px] text-muted-foreground">
            <span className="flex items-center gap-1">
              <div className="h-2 w-2 rounded-full bg-blue-500" />
              <Sparkles className="h-2.5 w-2.5 text-blue-500" />
              Gemini
            </span>
            <span className="flex items-center gap-1">
              <div className="h-2 w-2 rounded-full bg-orange-500" />
              <Zap className="h-2.5 w-2.5 text-orange-500" />
              Groq
            </span>
            <span className="ml-auto">Enter para enviar · Shift+Enter para nova linha</span>
          </div>
        )}

        <div className="flex gap-2 items-end">
          <Textarea
            ref={textareaRef}
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="Digite sua mensagem para Gemini e Groq simultaneamente..."
            className="flex-1 min-h-[48px] max-h-[200px] resize-none rounded-2xl text-sm"
            disabled={isLoading}
            rows={1}
          />
          <Button
            onClick={sendMessage}
            disabled={isLoading || !input.trim()}
            className="h-12 w-12 rounded-2xl p-0 shrink-0 shadow-lg shadow-primary/20"
          >
            {isLoading ? (
              <Loader2 className="h-5 w-5 animate-spin" />
            ) : (
              <Send className="h-5 w-5" />
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}
