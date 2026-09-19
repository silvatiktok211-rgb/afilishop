function isPrivateIpv4(hostname: string): boolean {
  const parts = hostname.split(".");
  if (parts.length !== 4 || parts.some((part) => !/^\d{1,3}$/.test(part))) return false;
  const octets = parts.map(Number);
  if (octets.some((value) => value < 0 || value > 255)) return false;
  const [a, b] = octets;

  return (
    a === 0 ||
    a === 10 ||
    a === 127 ||
    (a === 100 && b >= 64 && b <= 127) ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 198 && (b === 18 || b === 19)) ||
    a >= 224
  );
}

function isPrivateIpv6(hostname: string): boolean {
  const host = hostname.toLowerCase().replace(/^\[|\]$/g, "");
  if (!host.includes(":")) return false;
  if (host === "::" || host === "::1") return true;
  if (/^(fc|fd)/.test(host)) return true;
  if (/^fe[89ab]/.test(host)) return true;
  if (host.startsWith("::ffff:")) {
    return isPrivateIpv4(host.slice("::ffff:".length));
  }
  return false;
}

/**
 * Rejects URL forms that can directly target loopback, link-local, private
 * networks or cloud metadata. This is intentionally pure so it can be tested.
 *
 * DNS rebinding cannot be fully prevented without resolver/network controls;
 * callers must still avoid trusting redirects and should enforce egress policy
 * at the hosting layer when available.
 */
export function isSafePublicHttpUrl(value: string): boolean {
  try {
    const url = new URL(value);
    if (url.protocol !== "https:" && url.protocol !== "http:") return false;
    if (url.username || url.password) return false;
    if (url.port && !/^\d+$/.test(url.port)) return false;

    const hostname = url.hostname.toLowerCase().replace(/\.$/, "");
    if (
      !hostname ||
      hostname === "localhost" ||
      hostname.endsWith(".localhost") ||
      hostname.endsWith(".local") ||
      hostname === "metadata.google.internal" ||
      hostname.endsWith(".internal")
    ) {
      return false;
    }

    return !isPrivateIpv4(hostname) && !isPrivateIpv6(hostname);
  } catch {
    return false;
  }
}
