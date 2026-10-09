# Roadmap AfiliShop

## Em andamento
- [x] Preparar pacote de proposta de idade progressiva com SQL completo, SHAs, dependências e ajustes Android; nenhuma aplicação realizada.
- [ ] Implantar idade progressiva. BLOQUEIO: aprovação expressa da proposta e revisão da integração servidor/Android e da evidência Play antes da ativação.
- [ ] Otimizar o Android principal 1.4.24: abertura, navegação, listas, imagens e vídeos mais responsivos, sem alterar o visual.
- [ ] IA VIP: trazer preço/fotos/descrição automáticos. BLOQUEIO EXTERNO: o Mercado Livre responde "acesso negado" para leitura de anúncios (preço) com a conta/aplicativo conectado. Precisa liberar a permissão de leitura de anúncios no painel de desenvolvedor do Mercado Livre e reconectar.
- [x] Conexão com o Mercado Livre renovada (o acesso estava vencido desde 05/09).

## Concluído
- [x] Aplicar e validar capas de perfil com GIF/vídeo, áudio de primeira visita e troca segura no banco compartilhado.
- [x] Investigar por que as capas de perfil não aparecem no Android atual: o código disponível não consulta nem renderiza `profile_covers`.
- [x] Criar rotina protegida para remover Stories expirados do chat e seus arquivos privados.
- [x] Corrigir curtir / compartilhar / salvar vídeo (salvar agora fica na conta do usuário, sincronizado entre site e app).
- [x] Aviso automático (também no celular) quando alguém curte, comenta ou compartilha um vídeo, sempre agrupado em um único aviso.
