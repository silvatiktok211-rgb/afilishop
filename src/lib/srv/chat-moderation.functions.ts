import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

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

    // Fast path: heuristics
    let verdict: Verdict | null = quickHeuristics(content);

    // AI path (only for non-trivial / longer messages, to save credits)
    if (!verdict && content.trim().length >= 12) {
      const key = process.env.LOVABLE_API_KEY;
      if (key) {
        try {
          const resp = await fetch("https://ai.gateway.lovable.dev/v1/chat/completions", {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "Lovable-API-Key": key,
            },
            body: JSON.stringify({
              model: "google/gemini-3-flash-preview",
              messages: [
                {
                  role: "system",
                  content:
                    "Você é um moderador de chat. Classifique a mensagem do usuário e responda APENAS com JSON válido no formato: {\"flagged\":bool,\"severity\":\"low|medium|high\",\"category\":\"ofensa|assedio|golpe|spam|conteudo_sexual|nenhum\",\"reason\":\"curto\"}. Marque flagged=true apenas para: ofensas graves, assédio, golpes/pedidos de dinheiro suspeitos, spam claro, ou conteúdo sexual explícito.",
                },
                { role: "user", content },
              ],
              response_format: { type: "json_object" },
              temperature: 0.1,
            }),
          });
          if (resp.ok) {
            const json = await resp.json();
            const txt = json?.choices?.[0]?.message?.content;
            if (txt) {
              const parsed = JSON.parse(txt);
              if (parsed?.flagged) {
                verdict = {
                  flagged: true,
                  severity: ["low", "medium", "high"].includes(parsed.severity) ? parsed.severity : "medium",
                  category: String(parsed.category || "nenhum").slice(0, 40),
                  reason: String(parsed.reason || "").slice(0, 240),
                };
              }
            }
          }
        } catch (e) {
          console.error("[moderation] AI error", e);
        }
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
