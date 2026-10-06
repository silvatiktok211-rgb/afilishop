import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { verifyStartupPlayIntegrity } from "@/lib/srv/google-play.server";

const requestSchema = z.object({
  requestHash: z.string().regex(/^[A-Za-z0-9_-]{43}$/),
  integrityToken: z.string().min(20).max(32768),
});

const headers = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

export const Route = createFileRoute("/api/mobile/integrity/startup")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json(
            {
              ok: false,
              allowed: false,
              reason: "invalid_request",
              message: "A verificação de segurança está incompleta.",
            },
            { status: 400, headers },
          );
        }

        const parsed = requestSchema.safeParse(raw);
        if (!parsed.success) {
          return Response.json(
            {
              ok: false,
              allowed: false,
              reason: "invalid_request",
              message: "A verificação de segurança está incompleta.",
            },
            { status: 400, headers },
          );
        }

        try {
          const decision = await verifyStartupPlayIntegrity(
            parsed.data.integrityToken,
            parsed.data.requestHash,
          );

          if (!decision.allowed) {
            return Response.json(
              {
                ok: true,
                allowed: false,
                reason: decision.reason,
                message: decision.message,
              },
              { status: 403, headers },
            );
          }

          return Response.json(
            { ok: true, allowed: true, reason: "ok" },
            { status: 200, headers },
          );
        } catch (error) {
          console.error(
            "[mobile-integrity-startup] verification unavailable",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            {
              ok: false,
              allowed: false,
              reason: "verification_unavailable",
              message:
                "O serviço de segurança do AfiliShop não respondeu. Tente novamente.",
            },
            { status: 503, headers },
          );
        }
      },
    },
  },
});
