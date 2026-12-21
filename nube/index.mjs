// Recibe la copia de Plata y la guarda en Neon. Solo escribe: ninguna ruta devuelve datos.
import { createHash } from "node:crypto";
const conn = process.env.DATABASE_URL;
const api = "https://" + new URL(conn).hostname.replace(/^[^.]+/, "api") + "/sql";
const sql = async (query, params) => {
  const r = await fetch(api, { method: "POST", headers: { "Neon-Connection-String": conn }, body: JSON.stringify({ query, params }) });
  if (!r.ok) throw new Error("sql " + r.status);
  return r.json();
};
const out = (status, msg) => Response.json({ msg }, { status });
export default {
  async fetch(req) {
    try {
      const key = /^Bearer ([0-9a-f]{64})$/.exec(req.headers.get("authorization") ?? "")?.[1];
      if (!key) return out(401, "sin clave");
      // El código es la huella de la clave: se puede compartir, la clave no sale del teléfono.
      const code = createHash("sha256").update(key).digest("hex").slice(0, 32);
      const known = await sql("select 1 from devices where code = $1", [code]);
      if (!known.rows.length) return out(403, "sin autorizar");
      if (req.method === "DELETE") { await sql("delete from snapshots where code = $1", [code]); return out(200, "borrado"); }
      if (req.method !== "POST") return out(405, "solo escritura");
      if (Number(req.headers.get("content-length") ?? 0) > 4e6) return out(413, "muy grande");
      const body = await req.text();
      if (body.length > 4e6) return out(413, "muy grande");
      let d; try { d = JSON.parse(body); } catch { return out(400, "json"); }
      if (d?.app !== "Plata" || !Array.isArray(d.tx)) return out(400, "formato");
      await sql("insert into snapshots(code, data) values ($1, $2::jsonb) on conflict (code) do update set data = excluded.data, updated_at = now()", [code, body]);
      return out(200, "ok");
    } catch (e) { console.error(String(e)); return out(500, "error"); }
  },
};
