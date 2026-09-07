# AfiliShop Android Native (v1.4.7)

## Suporte a Usuários Anônimos

A partir da versão 1.4.7, o aplicativo suporta engajamento completo para usuários anônimos (sem login):

### Ações Permitidas sem Login
- ✅ **Curtir vídeos** - Clique no botão de coração
- ✅ **Comentar** - Escreva e publique comentários
- ✅ **Salvar vídeos** - Marque para assistir depois
- ✅ **Compartilhar** - Envie para redes sociais
- ✅ **Visualizar** - Registra visualizações
- ✅ **Ver perfis** - Acesse perfis públicos

### Ações que Exigem Login
- 🔒 **Seguir usuários** - Requer conta permanente
- 🔒 **Enviar mensagens** - Requer conta permanente
- 🔒 **Publicar vídeos** - Requer conta permanente

## Arquitetura

### Backend (Supabase)
- Row Level Security (RLS) permite `anon` em operações de leitura de engajamento
- Usuários anônimos inserem com `user_id IS NULL`
- Contadores sincronizados automaticamente via triggers
- Notificações não são enviadas para engajamento anônimo

### Frontend (Android)
- `ensureEngagementUser()` cria sessão anônima automaticamente
- Botões de curtir/comentar/salvar nunca ficam desativados
- Contadores sempre mostram valores precisos
- Sessão anônima persiste localmente

## Build & Release

### Gerar APK de Teste
```bash
cd android-native/source
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

### Gerar APK Assinado (Play Store)
```bash
./gradlew bundleRelease
# Bundle: app/build/outputs/bundle/release/app-release.aab
```

### Versão Atual
- **Version Code**: 18
- **Version Name**: 1.4.7
- **Package**: com.afilishop.app
- **Target API**: 34
- **Min API**: 26

## Testes

### Teste de Engajamento Anônimo
1. Iniciar app sem login
2. Navegar para Feed de Vídeos
3. Clicar em "Curtir" - deve funcionar sem login
4. Clicar em "Comentar" - deve abrir sheet com sucesso
5. Salvar vídeo - deve adicionar aos salvos
6. Compartilhar - deve abrir drawer de compartilhamento

### Teste de Contadores
1. Registrar engajamento anônimo
2. Verificar que contadores aumentam em tempo real
3. Fechar e reabrir app
4. Verificar que contadores persistem

## Troubleshooting

### Botões de engajamento desativados
- ✅ Corrigido: `ensureEngagementUser()` cria sessão anônima
- Verificar logs: `adb logcat | grep AfiliShop`

### Contadores não atualizam
- ✅ Corrigido: Triggers SQL sincronizam em tempo real
- Verificar Realtime do Supabase

### Notificações não chegam para anônimos
- ✅ Esperado: Notificações exigem conta permanente
- Usuários anônimos podem receber apenas em-app
