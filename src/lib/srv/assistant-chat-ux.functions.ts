import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantChat as baseAssistantChat } from "@/lib/srv/assistant.functions";

const chatSchema = z.object({
  stage: z.enum([
    "greeting",
    "no_results",
    "results",
    "ask_affiliate",
    "invalid_link",
    "ready_to_publish",
    "published",
    "limit_reached",
  ]),
  context: z.string().max(400).optional(),
});

function brazilHour() {
  try {
    const hour = new Intl.DateTimeFormat("pt-BR", {
      timeZone: "America/Sao_Paulo",
      hour: "2-digit",
      hour12: false,
    }).format(new Date());
    return Number(hour.replace(/\D/g, ""));
  } catch {
    return new Date().getHours();
  }
}

function greetingForNow() {
  const hour = brazilHour();
  if (hour >= 5 && hour < 12) return "Bom dia! O que vamos publicar hoje?";
  if (hour >= 12 && hour < 18) return "Boa tarde! O que vamos publicar hoje?";
  return "Boa noite! O que vamos publicar hoje?";
}

/**
 * Camada de UX do Assistente VIP.
 * Intercepta somente a saudação para respeitar o período do dia no Brasil.
 * As demais etapas continuam usando o comportamento original da IA.
 */
export const assistantChat = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => chatSchema.parse(data))
  .handler(async ({ data }) => {
    if (data.stage === "greeting") {
      return {
        ok: true as const,
        message: greetingForNow(),
        provider: "time-aware" as const,
      };
    }

    return baseAssistantChat({ data });
  });
