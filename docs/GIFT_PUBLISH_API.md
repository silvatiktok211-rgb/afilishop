# Publicação remota de presentes

API: https://afilishop.lovable.app/api/public/gifts/v1. A credencial exclusiva AFILISHOP_GIFTS_DEPLOY_TOKEN precisa ser criada como segredo no backend Lovable e como Actions repository secret no GitHub; use valor aleatório de pelo menos 32 bytes e nunca cole em chat ou commit. Publique o backend atualizado antes de habilitar o segredo. O acesso sem token deve retornar 401 após configuração; antes disso, 503 publisher_not_configured. A API usa a origem canônica do storage, com arquivos imutáveis.

## Pacotes
Coloque config.json, icon.png, gift.mp4 e gift_lite.mp4 (opcional) em public/gifts/<slug>/vN. O workflow manual suporta MP4 cinematográfico, checa hashes, dimensões, codec e duração. VAP e SVGA permanecem no contrato da API; precisam de validação específica antes de publicação. O limite da API é 25 MiB por animação, 2 MiB por ícone e 32 KiB por manifesto. Não sobrescreva versões existentes. As mídias devem estar no repositório de fato, não apenas no manifesto.

## GitHub Actions
Actions > AfiliShop - publicar presente > Run workflow, branch main. Preencha slug e version. Primeiro execute validate_only=true. Depois execute com validate_only=false e activate=false para enviar e cadastrar inativo. A ativação é global e exige confirmação do proprietário e teste do player. Para ativar, rode novamente com activate=true, validate_only=false. A execução recusa presentes já ativos. Não dispara build Android.

## Contrato HTTP
Authorization: Bearer <segredo>. GET /catalog consulta registros; POST /assets multipart com slug, version, sha256 e file; POST /gifts cadastra inativo; PATCH /gifts/:id atualiza dados ou nova versão; POST /gifts/:id/activate verifica arquivos e ativa; POST /gifts/:id/deactivate desativa. GET /operations?limit=50 consulta registros. URLs devem corresponder à origem do storage do próprio projeto e ao caminho /storage/v1/object/public/gift-catalog/gifts/<slug>/vN/<arquivo>.

Para desativar, use o endpoint autenticado ou painel admin existente. Não exponha credenciais. Custo de armazenamento/transferência depende do plano. Teste real ainda pendente; não ative até verificar no dispositivo e confirmar autorização. O script não cria credenciais nem transfere arquivos que não estão presentes no repositório.
