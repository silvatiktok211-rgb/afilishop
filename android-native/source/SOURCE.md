# Código editável do APK canônico

Esta é a única base nativa editável da AfiliShop. Ela foi recuperada usando como contrato o APK canônico de 284.999.512 bytes e mantém o mesmo pacote, telas, integrações e modelos.

Mudanças desta etapa:

- motion estilo Apple em navegação, cards, autenticação, splash e ícones principais;
- ícones da barra inferior com compressão ao toque, mola, elevação, rotação e seleção animada;
- login Google pelo OAuth do próprio site, restaurando a mesma conta do Supabase no aplicativo;
- validação e renovação automática da sessão;
- sincronização ao voltar ao primeiro plano e a cada 30 segundos enquanto o app está aberto;
- atualização compartilhada de produtos, Vitrine Premium, categorias, banners, vídeos, perfil, favoritos, VIP, notificações e conversas.

A referência original permanece em `../canonical-apk.json` e nunca é sobrescrita por um build de teste.
