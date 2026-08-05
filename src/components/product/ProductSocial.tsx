import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { getProductSocial } from "@/lib/product-social.functions";
import { ProductRatingSummary, type RatingSummary } from "@/components/product/ProductRatingSummary";
import { ProductPhotosStrip, type ProductPhoto } from "@/components/product/ProductPhotosStrip";
import {
  ProductCommentsList,
  type CommentSort,
  type SocialComment,
} from "@/components/product/ProductCommentsList";

const PAGE = 10;

/**
 * Camada social do produto: avaliações, fotos de usuários e comentários.
 * Tudo escopado ao `productId` — nada é compartilhado entre produtos.
 */
export function ProductSocial({ productId }: { productId: string }) {
  const { user } = useAuth();
  const load = useServerFn(getProductSocial);

  const [sort, setSort] = useState<CommentSort>("relevant");
  const [comments, setComments] = useState<SocialComment[]>([]);
  const [total, setTotal] = useState(0);
  const [photos, setPhotos] = useState<ProductPhoto[]>([]);
  const [ratings, setRatings] = useState<RatingSummary>({ average: 0, total: 0, distribution: {} });
  const [page, setPage] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [likedComments, setLikedComments] = useState<Set<string>>(new Set());
  const [likedPhotos, setLikedPhotos] = useState<Set<string>>(new Set());
  const sortRef = useRef(sort);
  sortRef.current = sort;

  const fetchPage = useCallback(
    async (nextPage: number, replace: boolean) => {
      const res: any = await load({
        data: { productId, limit: PAGE, offset: nextPage * PAGE, sort: sortRef.current },
      });
      setTotal(res.totalComments ?? 0);
      setPhotos(res.photos ?? []);
      setRatings(res.ratings ?? { average: 0, total: 0, distribution: {} });
      setComments((prev) => (replace ? res.comments : [...prev, ...res.comments]));
    },
    [load, productId],
  );

  const refresh = useCallback(() => {
    setPage(0);
    fetchPage(0, true).catch(() => {});
  }, [fetchPage]);

  useEffect(() => {
    refresh();
  }, [refresh, sort]);

  // Curtidas do usuário atual (comentários e fotos deste produto)
  const loadMyLikes = useCallback(async () => {
    if (!user) {
      setLikedComments(new Set());
      setLikedPhotos(new Set());
      return;
    }
    const [{ data: cl }, { data: pl }] = await Promise.all([
      supabase.from("product_comment_likes").select("comment_id").eq("user_id", user.id),
      supabase.from("product_photo_likes").select("photo_id").eq("user_id", user.id),
    ]);
    setLikedComments(new Set((cl ?? []).map((r: any) => r.comment_id)));
    setLikedPhotos(new Set((pl ?? []).map((r: any) => r.photo_id)));
  }, [user]);

  useEffect(() => {
    loadMyLikes();
  }, [loadMyLikes]);

  const onChanged = useCallback(() => {
    refresh();
    loadMyLikes();
  }, [refresh, loadMyLikes]);

  // Atualização em tempo real deste produto
  useEffect(() => {
    const channel = supabase
      .channel(`product-social-${productId}`)
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "product_comments", filter: `product_id=eq.${productId}` },
        () => refresh(),
      )
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "product_photos", filter: `product_id=eq.${productId}` },
        () => refresh(),
      )
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "product_ratings", filter: `product_id=eq.${productId}` },
        () => refresh(),
      )
      .subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
  }, [productId, refresh]);

  const hasMore = useMemo(() => comments.length < total, [comments.length, total]);

  const loadMore = async () => {
    setLoadingMore(true);
    const next = page + 1;
    try {
      await fetchPage(next, false);
      setPage(next);
    } finally {
      setLoadingMore(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl px-4 pb-4">
      <ProductRatingSummary productId={productId} summary={ratings} onChanged={onChanged} />
      <ProductPhotosStrip productId={productId} photos={photos} likedIds={likedPhotos} onChanged={onChanged} />
      <ProductCommentsList
        productId={productId}
        comments={comments}
        total={total}
        sort={sort}
        onSort={setSort}
        likedIds={likedComments}
        onChanged={onChanged}
        onLoadMore={loadMore}
        hasMore={hasMore}
        loadingMore={loadingMore}
      />
    </div>
  );
}
