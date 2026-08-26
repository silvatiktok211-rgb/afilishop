import { resolveShareUrl, unwrapVerificationUrl } from "@/lib/srv/vip-ml.server";
console.log(unwrapVerificationUrl("https://www.mercadolivre.com.br/gz/account-verification?go=https%3A%2F%2Fwww.mercadolivre.com.br%2Fp%2FMLB25698144&tid=8"));
console.log(await resolveShareUrl("https://produto.mercadolivre.com.br/MLB-4070152739-x-_JM"));
console.log(await resolveShareUrl("https://www.mercadolivre.com.br/p/MLB25698144"));
