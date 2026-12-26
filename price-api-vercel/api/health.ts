import type { VercelRequest, VercelResponse } from "@vercel/node";

export default function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method === "OPTIONS") {
    return res.status(204).end();
  }

  return res.status(200).json({
    ok: true,
    service: "zhrachka-price-api",
    version: "1.0.0",
    mode: process.env.PRICE_FEED_URL ? "external_feed" : "starter_catalog",
    timestamp: new Date().toISOString()
  });
}
