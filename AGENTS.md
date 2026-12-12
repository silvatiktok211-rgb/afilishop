# AfiliShop Android — versão de trabalho

Para qualquer pedido sobre o aplicativo Android AfiliShop, use o repositório `silvatiktok211-rgb/afilishop`, branch `build/afilishop-2026-10-09-unificado`, diretório `android-native/source`. A referência atual é a edição unificada 1.4.24, código 45, com Codemagic. Confira a branch de destino antes de editar ou publicar. Se a sessão abrir em `main`, consulte a branch unificada e faça as mudanças a partir dela. Use outra base somente por solicitação explícita do proprietário.

Compile e publique APK somente quando o proprietário pedir. Como um push de código Android para a branch unificada aciona o GitHub Actions, preserve o trabalho em andamento sem disparar esse push até a autorização de compilação.

# Architecture rules

- Track live attendance in a per-user membership table before changing aggregate viewer counts, because caller-supplied joins must be idempotent.
- Android screen data uses stale-while-revalidate with shared refresh windows, so navigation never clears usable content or repeats fresh requests.
- The web age gate blocks navigation only on an enabled, account-scoped snapshot; refresh failures preserve the last decision without granting server-side permissions.- Video posts run a pre-publish adult-content check (description + one frame) via checkVideoBeforePublish; it fails open on AI errors so posting never breaks.
- Moderation feedback for chat and comments is shown inline where the user is acting (auto-dismiss after 7s), never via the notifications table, so users are corrected in context without inbox noise.
- The secondary Cloudflare review worker (scripts/secondary-ai-worker.ts) runs only in a Node+FFmpeg runner (manual GitHub Actions workflow), never in the workerd bundle, and only writes advisory candidates; the Lovable pre-publish check stays primary.
- The web "Para você" feed ranks via the SQL function personalized_video_feed (likes + watched-video embedding affinity, recency, popularity); no AI call per view, falls back to chronological on failure.
- AI video topics (social_videos.ai_topics) come only from the pre-publish check and are HMAC-signed server-side; client-supplied topics without a valid signature are ignored.
