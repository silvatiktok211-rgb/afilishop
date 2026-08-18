/**
 * Video Prefetch Hook
 * Pré-carrega inteligentemente o próximo vídeo usando requestIdleCallback
 * Falha silenciosamente, sem quebrar a experiência
 */

import { useEffect } from 'react';

export function usePrefetchVideo(videoUrl: string | undefined, shouldPrefetch: boolean) {
  useEffect(() => {
    // Validações de segurança
    if (!videoUrl || !shouldPrefetch) {
      return;
    }

    // Verificar se o navegador suporta requestIdleCallback
    if (typeof window === 'undefined' || typeof (window as any).requestIdleCallback === 'undefined') {
      return;
    }

    try {
      // Agendar prefetch para quando o navegador estiver ocioso
      (window as any).requestIdleCallback(
        () => {
          try {
            // Apenas fazer uma requisição HEAD para verificar se o vídeo existe
            // Não baixamos o arquivo inteiro, apenas confirmamos disponibilidade
            fetch(videoUrl, {
              method: 'HEAD',
              mode: 'no-cors', // Evitar issues de CORS
              cache: 'force-cache', // Usar cache do navegador
            }).catch(() => {
              // Falhar silenciosamente - o vídeo será carregado normalmente ao precisar
            });
          } catch {
            // Ignorar erros de network
          }
        },
        { timeout: 2000 }, // Máximo 2 segundos esperando
      );
    } catch {
      // Navegador não suporta requestIdleCallback, sem problema
    }
  }, [videoUrl, shouldPrefetch]);
}
