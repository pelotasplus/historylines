const encoder = new TextEncoder();

async function same(given, expected) {
  const [a, b] = await Promise.all([given, expected].map((text) => crypto.subtle.digest("SHA-256", encoder.encode(text))));
  return crypto.subtle.timingSafeEqual(a, b);
}

function passwordIn(request) {
  const [scheme, encoded] = (request.headers.get("Authorization") ?? "").split(" ");
  if (scheme.toLowerCase() !== "basic" || !encoded) return null;
  try {
    const login = atob(encoded);
    return login.slice(login.indexOf(":") + 1);
  } catch {
    return null;
  }
}

export default {
  async fetch(request, env) {
    const given = passwordIn(request);
    if (env.SITE_PASSWORD && given !== null && (await same(given, env.SITE_PASSWORD))) {
      return env.ASSETS.fetch(request);
    }
    return new Response("Password needed", {
      status: 401,
      headers: { "WWW-Authenticate": 'Basic realm="Historyline"', "Cache-Control": "no-store" },
    });
  },
};
