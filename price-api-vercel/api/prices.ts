import type { VercelRequest, VercelResponse } from "@vercel/node";

interface PriceItem {
  id: string;
  brand: string;
  title: string;
  unit: string;
  priceByn: number;
  storeName: string;
  isFlavorGroup?: boolean;
  availableFlavors?: string[];
  keywords?: string[];
}

// Стартовый каталог-пример. Когда подключишь свой источник/БД (Supabase, Neon, Upstash или фид),
// просто задай переменную окружения PRICE_FEED_URL в настройках Vercel.
const STARTER_CATALOG: PriceItem[] = [
  {
    id: "sav_milk_32",
    brand: "Савушкин",
    title: "Молоко 3.2%",
    unit: "1 л",
    priceByn: 2.45,
    storeName: "Евроопт",
    keywords: ["молоко"]
  },
  {
    id: "bk_milk_32",
    brand: "Бабушкина крынка",
    title: "Молоко 3.2%",
    unit: "930 мл",
    priceByn: 2.29,
    storeName: "Соседи",
    keywords: ["молоко"]
  },
  {
    id: "mm_milk_32",
    brand: "Молочный мир",
    title: "Молоко 3.2%",
    unit: "1 л",
    priceByn: 2.35,
    storeName: "Гиппо",
    keywords: ["молоко"]
  },
  {
    id: "sav_tvorozhok",
    brand: "Савушкин",
    title: "Творожок (линейка, любой вкус)",
    unit: "120 г",
    priceByn: 1.69,
    storeName: "Евроопт",
    isFlavorGroup: true,
    availableFlavors: ["Любой", "Ваниль", "Клубника", "Персик", "Черника", "Вишня"],
    keywords: ["творожок", "творожк"]
  },
  {
    id: "dan_tvorozhok",
    brand: "Даниссимо / Danone",
    title: "Творожок (линейка, любой вкус)",
    unit: "130 г",
    priceByn: 2.45,
    storeName: "Корона",
    isFlavorGroup: true,
    availableFlavors: ["Любой", "Карамель", "Шоколадная крошка", "Клубника", "Ваниль"],
    keywords: ["творожок", "творожк"]
  },
  {
    id: "sav_cheese",
    brand: "Брест-Литовск",
    title: "Сыр Классический 45%",
    unit: "200 г",
    priceByn: 5.99,
    storeName: "Евроопт",
    keywords: ["сыр"]
  },
  {
    id: "dz_chicken_fillet",
    brand: "Дзержинка",
    title: "Филе цыплёнка-бройлера",
    unit: "1 кг",
    priceByn: 13.90,
    storeName: "Евроопт",
    keywords: ["куриное филе", "курица", "филе"]
  },
  {
    id: "sol_eggs_c0",
    brand: "Солигорская птицефабрика",
    title: "Яйца куриные С0",
    unit: "10 шт",
    priceByn: 3.99,
    storeName: "Евроопт",
    keywords: ["яйца", "яйцо"]
  }
];

let cachedFeed: { loadedAt: number; items: PriceItem[] } | null = null;
const CACHE_TTL_MS = 10 * 60 * 1000;

async function loadCatalog(): Promise<{ source: string; items: PriceItem[] }> {
  const feedUrl = process.env.PRICE_FEED_URL;
  if (!feedUrl) {
    return { source: "starter_catalog", items: STARTER_CATALOG };
  }

  const now = Date.now();
  if (cachedFeed && now - cachedFeed.loadedAt < CACHE_TTL_MS) {
    return { source: "external_feed_cache", items: cachedFeed.items };
  }

  const resp = await fetch(feedUrl, { headers: { Accept: "application/json" } });
  if (!resp.ok) {
    throw new Error(`External feed responded with HTTP ${resp.status}`);
  }
  const data = await resp.json();
  const items: PriceItem[] = Array.isArray(data) ? data : (Array.isArray(data?.items) ? data.items : []);
  cachedFeed = { loadedAt: now, items };
  return { source: "external_feed", items };
}

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method === "OPTIONS") {
    return res.status(204).end();
  }

  // Необязательная защита токеном: задай API_KEY в Vercel Env, если хочешь приватный доступ
  const requiredKey = process.env.API_KEY;
  if (requiredKey) {
    const authHeader = req.headers.authorization || "";
    if (authHeader !== `Bearer ${requiredKey}`) {
      return res.status(401).json({ ok: false, error: "Unauthorized" });
    }
  }

  const rawQuery = typeof req.query.q === "string" ? req.query.q.trim().toLowerCase() : "";
  const rawStores = typeof req.query.stores === "string" ? req.query.stores : "";
  const allowedStores = rawStores
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);

  try {
    const { source, items } = await loadCatalog();
    const filtered = items.filter((item) => {
      const matchesStore =
        allowedStores.length === 0 || allowedStores.includes(item.storeName.toLowerCase());
      if (!matchesStore) return false;
      if (!rawQuery) return true;
      const inTitle = item.title.toLowerCase().includes(rawQuery);
      const inBrand = item.brand.toLowerCase().includes(rawQuery);
      const inKeywords = (item.keywords || []).some(
        (kw) => rawQuery.includes(kw.toLowerCase()) || kw.toLowerCase().includes(rawQuery)
      );
      return inTitle || inBrand || inKeywords;
    });

    res.setHeader("Cache-Control", "s-maxage=300, stale-while-revalidate=600");
    return res.status(200).json({
      ok: true,
      source,
      updatedAt: new Date().toISOString(),
      items: filtered.slice(0, 30)
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Server error";
    return res.status(502).json({ ok: false, error: message });
  }
}
