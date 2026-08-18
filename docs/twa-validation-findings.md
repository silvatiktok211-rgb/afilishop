# Evidências de validação do TWA

Data da verificação: 18 de agosto de 2026.

O domínio `https://afilishop.lovable.app/` carregou em produção com a identidade AfiliShop, busca, login, VIP, categorias, banners, cards de produtos, atalhos de navegação e layout de vitrine. A captura visual mostrou uma grade responsiva de categorias e produtos, com controles de menu e busca.

No viewport de validação do navegador, `window.innerWidth` foi 1280 e `window.innerHeight` foi 1100. A página declarou `meta[name="viewport"]` como `width=device-width, initial-scale=1, viewport-fit=cover`, declarou o Manifest PWA em `https://afilishop.lovable.app/manifest.json` e informou suporte a Service Worker.

As URLs de produção verificadas anteriormente responderam com HTTP 200: `/manifest.json`, `/firebase-messaging-sw.js` e `/.well-known/assetlinks.json`. O `assetlinks.json` publicado contém o package `app.lovable.afilishop.twa` e o fingerprint SHA-256 configurado no `android/twa-manifest.json`.
