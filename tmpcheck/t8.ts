import { resolveCatalogByTitle } from "../src/lib/srv/vip-ml.server";
const r = await resolveCatalogByTitle("fone bluetooth redmi buds", {}, "MLB6483255322");
console.log("direct:", r && { t: r.title, p: r.price });
