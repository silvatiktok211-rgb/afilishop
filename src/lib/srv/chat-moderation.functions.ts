import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { moderateCommunityText } from "@/lib/srv/openai-moderation.server";

const Input = z.object({
  messageId: z.string().uuid(),
  conversationId: z.string().uuid(),
  senderId: z.string().uuid(),
  content: z.string().min(1).max(4000),
});

type Verdict = {
  flagged: boolean;
  severity: "low" | "medium" | "high";
  category: string;
  reason: string;
};

// Quick local pre-filter: obvious phishing / suspicious links / money requests
function quickHeuristics(text: string): Verdict | null {
  const t = text.toLowerCase();
  const suspiciousLinks =
    /(bit\.ly|tinyurl|t\.me\/|wa\.me\/\d{8,}|free\-?pix|premio|sorteio.*click|reivindicar.*premio)/i;
  const moneyAsk =
    /(me\s+(envie|manda|transfere|pix)|chave\s+pix|preciso\s+de\s+(dinheiro|grana)|deposit[ae]\s+r\$|emprest[ae]\s+r?\$?)/i;
  const slurs = /(porra\s+caralh|filh[ao]\s+da\s+put|vai\s+toma\s+no)/i;

  if (suspiciousLinks.test(t))
    return { flagged: true, severity: "medium", category: "phishing", reason: "Link suspeito detectado" };
  if (moneyAsk.test(t))
    return { flagged: true, severity: "high", category: "golpe_financeiro", reason: "Possível pedido de dinheiro/golpe" };
  if (slurs.test(t))
    return { flagged: true, severity: "medium", category: "ofensa", reason: "Linguagem ofensiva" };
  return null;
}

export const moderateChatMessage = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => Input.parse(d))
  .handler(async ({ data, context }) => {
    const { messageId, conversationId } = data;
    const { data: message, error: messageError } = await context.supabase
      .from("messages")
      .select("id,conversation_id,sender_id,content")
      .eq("id", messageId)
      .eq("conversation_id", conversationId)
      .maybeSingle();
    if (messageError || !message || message.sender_id !== context.userId) {
      throw new Error("Forbidden: message moderation is limited to the sender's own message");
    }
    const senderId = context.userId;
    const content = message.content;

    // Heurística local continua como fallback rápido; OpenAI classifica o restante.
    let verdict: Verdict | null = quickHeuristics(content);
    if (!verdict) {
      const ai = await moderateCommunityText({
        text: content,
        surface: "direct_message",
        userId: senderId,
        contentId: messageId,
      });
      if (ai.decision !== "allow") {
        const severity = ai.decision === "block" ? "high" : "medium";
        verdict = {
          flagged: true,
          severity,
          category: ai.categories[0] || "revisao_openai",
          reason: ai.error
            ? "A moderação automática não pôde concluir a análise; encaminhada para revisão."
            : `Conteúdo sinalizado pela moderação OpenAI: ${ai.categories.join(", ") || "revisão necessária"}`,
        };
      }
    }

    if (!verdict?.flagged) return { flagged: false };

    // Use admin client to write flag + mark message
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    await supabaseAdmin.from("message_flags").insert({
      message_id: messageId,
      conversation_id: conversationId,
      sender_id: senderId,
      category: verdict.category,
      severity: verdict.severity,
      reason: verdict.reason,
    });
    await supabaseAdmin
      .from("messages")
      .update({ is_flagged: true, flag_reason: verdict.reason, flag_severity: verdict.severity })
      .eq("id", messageId);

    // High severity → notify all admins
    if (verdict.severity === "high") {
      const { data: admins } = await supabaseAdmin
        .from("user_roles")
        .select("user_id")
        .eq("role", "admin");
      if (admins?.length) {
        await supabaseAdmin.from("notifications").insert(
          admins.map((a: { user_id: string }) => ({
            user_id: a.user_id,
            title: "🚨 Mensagem suspeita no chat",
            body: `${verdict!.category}: ${verdict!.reason}`,
            type: "admin" as const,
            link: "/admin/mensagens",
          })),
        );
      }
    }

    return { flagged: true, severity: verdict.severity, category: verdict.category };
  });


const PreflightInput = z.object({
  conversationId: z.string().uuid(),
  content: z.string().trim().min(1).max(4000),
});

export const preflightChatMessage = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => PreflightInput.parse(d))
  .handler(async ({ data, context }) => {
    const { data: conversation, error } = await context.supabase
      .from("conversations")
      .select("id,user_a,user_b,status")
      .eq("id", data.conversationId)
      .maybeSingle();

    if (error || !conversation ||
      (conversation.user_a !== context.userId && conversation.user_b !== context.userId)) {
      throw new Error("Conversa não encontrada ou acesso não permitido.");
    }

    if (conversation.status !== "accepted") {
      throw new Error("Aceite a solicitação de conversa antes de enviar mensagens.");
    }

    const moderation = await moderateCommunityText({
      text: data.content,
      surface: "direct_message",
      userId: context.userId,
    });

    if (moderation.decision !== "allow") {
      throw new Error(
        moderation.error === "provider_unavailable"
          ? "A verificação de segurança está temporariamente indisponível. Tente novamente."
          : "Sua mensagem não foi enviada porque precisa passar por uma revisão de segurança.",
      );
    }

    return { allowed: true as const };
  });
