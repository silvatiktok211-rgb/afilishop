/**
 * Profile Cache Layer
 * Reduz queries redundantes ao Supabase mantendo dados frescos
 * Cache automático com TTL para dados de perfil
 */

interface CacheEntry<T> {
  data: T;
  timestamp: number;
}

class ProfileCache {
  private cache = new Map<string, CacheEntry<any>>();
  private readonly TTL = 5 * 60 * 1000; // 5 minutos
  private requestInFlight = new Map<string, Promise<any>>();

  /**
   * Obter perfis em batch com cache automático
   * @param userIds IDs dos usuários a buscar
   * @param supabase Cliente Supabase
   * @returns Array de perfis (cached ou fresh)
   */
  async getBatch(userIds: string[], supabase: any): Promise<(any | null)[]> {
    if (!userIds || userIds.length === 0) {
      return [];
    }

    // Filtrar IDs já em cache e não expirados
    const now = Date.now();
    const cached = userIds.filter((id) => {
      const entry = this.cache.get(id);
      return entry && now - entry.timestamp < this.TTL;
    });

    const uncached = userIds.filter(
      (id) => !this.cache.has(id) || now - (this.cache.get(id)?.timestamp || 0) >= this.TTL,
    );

    // Se todos estão em cache e frescos, retornar rápido
    if (uncached.length === 0) {
      return userIds.map((id) => this.cache.get(id)?.data || null);
    }

    // Buscar apenas os não-cacheados
    try {
      // Evitar race conditions: se já há uma requisição em flight para esse lote, esperar
      const cacheKey = `batch-${uncached.join(',')}`;
      if (this.requestInFlight.has(cacheKey)) {
        await this.requestInFlight.get(cacheKey);
      } else {
        const promise = supabase
          .from("profiles_public")
          .select('id,display_name,avatar_url')
          .in('id', uncached)
          .limit(100);

        this.requestInFlight.set(cacheKey, promise);

        const { data, error } = await promise;

        this.requestInFlight.delete(cacheKey);

        if (error) {
          console.warn('Erro ao buscar perfis:', error.message);
          // Retornar nulls ao invés de quebrar
          return userIds.map((id) => this.cache.get(id)?.data || null);
        }

        // Guardar cada perfil no cache com timestamp
        (data || []).forEach((profile: any) => {
          this.cache.set(profile.id, {
            data: profile,
            timestamp: now,
          });
        });
      }
    } catch (error) {
      console.warn('Erro inesperado ao cachear perfis:', error);
      // Fallback: retornar o que temos em cache mesmo se expirado
      return userIds.map((id) => this.cache.get(id)?.data || null);
    }

    // Retornar todos (cached + recém-buscados)
    return userIds.map((id) => this.cache.get(id)?.data || null);
  }

  /**
   * Invalidar um perfil específico do cache
   */
  invalidate(userId: string): void {
    this.cache.delete(userId);
  }

  /**
   * Limpar todo o cache (útil ao logout)
   */
  clear(): void {
    this.cache.clear();
    this.requestInFlight.clear();
  }

  /**
   * Obter estatísticas do cache (debug)
   */
  getStats() {
    return {
      size: this.cache.size,
      inFlight: this.requestInFlight.size,
    };
  }
}

// Singleton
export const profileCache = new ProfileCache();
