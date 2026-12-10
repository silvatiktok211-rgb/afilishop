# AfiliShop: classificação de áudio **online** na AWS — experimento

**Não implantado.** Este código não modifica Android, Lovable ou banco de produção. A análise acontece **somente na AWS**, nunca no celular.

## Escopo
- **Vosk PT-BR** transcreve até 90 segundos de fala do vídeo.
- **Multilingual E5 Small** compara o significado da transcrição com descrições de assuntos.
- Produz JSON com vídeo, transcrição e assuntos candidatos ou `uncertain` (não inventa tópico).
- Não decide faixa etária, segurança, nem altera automaticamente a moderação.
- Persistência experimental: **JSON em S3 privado**, não no banco ainda. A integração ao algoritmo requer endpoint autenticado do backend que valide vídeo, procedência e schema antes de gravar metadados pesquisáveis.

## Fluxo previsto
1. Ao concluir publicação, **backend confiável** envia tarefa SQS identificando vídeo e mídia **em bucket S3 privado**.
2. Lambda usa ffmpeg -> PCM 16k mono -> Vosk -> E5 e grava `s3://OUTPUT_BUCKET/results/VIDEO_ID.json`.
3. Um processo backend autenticado lerá os resultados e indexará os assuntos no banco; **ainda não está implementado**.

Observação: vídeos atuais estão no Cloudflare R2. É necessário projetar passagem autorizada R2 -> S3 (ou uma opção de leitura autenticada), sem expor tokens/URLs e sem transferir o vídeo inteiro desnecessariamente. Não apontar esta Lambda diretamente para URLs fornecidas pelo app.

## Recursos AWS necessários
- ECR privado para imagem Lambda;
- Lambda baseada em imagem de contêiner (sem GPU), ambiente x86_64;
- SQS para fila com partial batch failures e fila morta;
- buckets S3 privados para entrada e saída, com ciclo de vida curto;
- IAM mínimo: S3:GetObject do input, S3:PutObject no output, SQS consume e CloudWatch Logs.
- AWS Budgets + alarmes, reserva de concorrência baixa e limite de tarefas. **Alarme AWS Budgets não garante interrupção da cobrança.**
- Aumentar memória inicialmente para 2048 MB e timeout 180 s (provisório); medir o uso real, custo e tamanho da imagem ANTES de produção.

## Regras de privacidade e segurança
- Criptografar buckets, permitir apenas identidades internas, expirar mídia temporária.
- Não usar vídeo/transcrição para moderação de segurança.
- Não registrar falas completas em logs de aplicação.
- Respeitar consentimento, retenção e privacidade de pessoas gravadas.

## Validação antes de qualquer deploy
- Testes de fala PT-BR, vídeos sem voz, ruído, negação e múltiplos assuntos.
- Calibrar score E5 com amostra rotulada; `0.77` e `0.035` são **pontos de partida, não probabilidades**.
- Testar disponibilidade do pacote `ffmpeg-free` no ambiente AL2023, build e arquitetura. **Dockerfile é uma proposta e não foi compilado**.
- Perfil real de CPU/memória: um modelo semântico pode exigir mais de 1 GB, por isso **não pressupor custo US$0 ou 40 segundos**.
- Abrir PR e revisar; não implantar sem verificar os créditos AWS elegíveis.

## Instruções de teste (sem deploy)
```bash
docker build -t afilishop-audio-topics .
# Requer AWS SAM ou runtime Lambda, bucket S3 de teste, IAM e modelos disponíveis.
```
