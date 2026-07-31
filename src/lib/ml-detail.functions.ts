import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";

export const getPublicMLDetail = createServerFn({ method: "POST" })
  .inputValidator((d: unknown) =>
    z.object({ productId: z.string().trim().min(3).max(64) }).parse(d),
  )
  .handler(async ({ data }) => {
    const { fetchPublicMLDetail } = await import("@/lib/srv/ml-detail.server");
    return fetchPublicMLDetail(data.productId);
  });
