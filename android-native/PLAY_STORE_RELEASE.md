# AfiliShop Android — Play Store

## Identidade do pacote

- Pacote de produção: `com.afilishop.app`
- Pacote da prévia instalável: `com.afilishop.app.debug`
- Versão: `1.4.0` (`versionCode 11`)
- Android alvo: API 36
- Formato de publicação: Android App Bundle (`.aab`)

O pacote de produção nunca usa a chave `debug`. A compilação só aplica a chave
de upload quando estas variáveis protegidas estão presentes:

- `AFILISHOP_KEYSTORE_BASE64`
- `AFILISHOP_KEYSTORE_PASSWORD`
- `AFILISHOP_KEY_ALIAS`
- `AFILISHOP_KEY_PASSWORD`

## Antes do envio

1. Confirmar no Play Console que o identificador do aplicativo é
   `com.afilishop.app`. Um aplicativo já publicado com outro identificador não
   pode receber este AAB como atualização.
2. Cadastrar a chave de upload nos segredos protegidos do repositório.
3. Compilar `bundleRelease` e verificar a assinatura do AAB.
4. Depois de ativar o Play App Signing, adicionar a impressão SHA-256 do
   certificado de assinatura da Play em `public/.well-known/assetlinks.json`.
5. Publicar o site e testar o fluxo Google completo em um aparelho físico:
   escolher conta, fechar automaticamente a autenticação e abrir o perfil já
   conectado.
6. Testar compra e restauração de VIP com uma conta de teste da Play.

## URLs públicas da ficha

- Política de privacidade: `https://afilishop.lovable.app/privacidade`
- Exclusão de conta: `https://afilishop.lovable.app/excluir-conta`
- Termos e regras da comunidade: `https://afilishop.lovable.app/termos`

## Declaração de segurança de dados

Revisar no Play Console, conforme o comportamento real da versão publicada:

- conta: nome, e-mail, foto, telefone opcional e identificador do usuário;
- conteúdo do usuário: vídeos, imagens, comentários e mensagens;
- atividade: curtidas, favoritos, seguidores, cliques e notificações;
- assinatura/VIP: estado da compra e benefícios; o pagamento é processado pela
  Google Play Billing e o aplicativo não armazena dados completos do cartão;
- diagnóstico técnico necessário a segurança, sincronização e entrega de push;
- câmera, microfone e mídia são usados apenas quando a pessoa grava, fotografa
  ou escolhe conteúdo para publicar.

## Conteúdo gerado pelo usuário

O aplicativo inclui aceite das regras antes de publicar, denúncia de vídeo e
comentário, bloqueio/desbloqueio de contas, exclusão do próprio vídeo/comentário
e canal de moderação. Validar as políticas RLS do Supabase antes de cada release.

## Checklist funcional

- [ ] Home, busca, produtos, banners e categorias reais
- [ ] Google volta automaticamente e cria/restaura a sessão no mesmo Supabase
- [ ] Perfil mostra foto, bio, métricas, vídeos 9:14 e produtos do usuário
- [ ] Vídeo abre no item correto, com comentário, denúncia, bloqueio e exclusão
- [ ] Galeria, câmera, microfone, gravação, capa e upload em streaming
- [ ] VIP bloqueado sem login e liberado somente por `effective_tier`
- [ ] Perfil, segurança, privacidade, notificações, bloqueios e exclusão de conta
- [ ] Política de privacidade e exclusão acessíveis fora do aplicativo
- [ ] APK de prévia e AAB passam lint, testes, R8 e inspeção do conteúdo real
