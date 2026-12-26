import type { VercelRequest, VercelResponse } from "@vercel/node";

const USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

interface RecipeResult {
  id: string;
  title: string;
  description: string;
  cookingTimeMinutes: number;
  category: string;
  imageUrl: string;
  calories: number;
  sourceUrl: string;
  ingredients: Array<{
    name: string;
    amount: string;
    estimatedPriceByn: number;
    storeName: string;
  }>;
  steps: string[];
}

function decodeHtml(str: string): string {
  return str
    .replace(/&quot;/g, '"')
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&nbsp;/g, " ")
    .replace(/&ndash;/g, "–")
    .replace(/&mdash;/g, "—")
    .replace(/&laquo;/g, "«")
    .replace(/&raquo;/g, "»")
    .replace(/&#(\d+);/g, (_, code) => String.fromCharCode(Number(code)))
    .replace(/\s+/g, " ")
    .trim();
}

function stripTags(html: string): string {
  return decodeHtml(html.replace(/<[^>]+>/g, " "));
}

function guessCategory(title: string): string {
  const t = title.toLowerCase();
  if (/(суп|борщ|солянк|уха|бульон|щи|окрошк|харчо)/.test(t)) return "SOUP";
  if (/(рыб|лосос|семг|форел|треск|горбуш|кревет|кальмар|селедк|минтай)/.test(t)) return "FISH";
  if (/(торт|пирог|кекс|десерт|печень|блин|оладь|сырник|чизкейк|шарлотк|булочк)/.test(t)) return "DESERT";
  if (/(салат|овощ|кабачк|баклаж|рагу|винегрет|капуст|гриб)/.test(t)) return "VEGGIE";
  if (/(омлет|тост|бутерброд|сэндвич|яичниц|завтрак|каша|овсянк)/.test(t)) return "FAST";
  if (/(пюре|гарнир|гречк|рис|макарон|паста|картофел|драник)/.test(t)) return "SIDE_DISH";
  return "MEAT";
}

function parseMinutes(html: string): number {
  const isoMatch = html.match(/itemprop=["'](?:totalTime|cookTime)["'][^>]*content=["']([^"']+)["']/i);
  if (isoMatch) {
    const iso = isoMatch[1];
    const h = Number((iso.match(/(\d+)H/i) || [])[1] || 0);
    const m = Number((iso.match(/(\d+)M/i) || [])[1] || 0);
    if (h * 60 + m > 0) return h * 60 + m;
  }
  const rusMatch = html.match(/(\d+)\s*(?:ч\.?|час)/i);
  const minMatch = html.match(/(\d+)\s*(?:мин)/i);
  const total = (rusMatch ? Number(rusMatch[1]) * 60 : 0) + (minMatch ? Number(minMatch[1]) : 0);
  return total > 0 && total <= 300 ? total : 30;
}

function estimateIngredientPriceByn(name: string): number {
  const n = name.toLowerCase();
  if (/(лосос|семг|форел|кревет|говядин|телятин)/.test(n)) return 9.5;
  if (/(куриц|курин|филе|индейк|свинин|фарш|бекон)/.test(n)) return 6.2;
  if (/(сыр|сливочн|масло слив|творог)/.test(n)) return 3.6;
  if (/(яйц|молок|сметан|сливк|кефир)/.test(n)) return 2.4;
  if (/(соль|перец|спец|приправ|сахар|чеснок|укроп|петрушк|зелен)/.test(n)) return 0.7;
  return 2.0;
}

async function fetchRecipePage(url: string, defaultStore: string): Promise<RecipeResult | null> {
  try {
    const resp = await fetch(url, {
      headers: {
        "User-Agent": USER_AGENT,
        Accept: "text/html,application/xhtml+xml"
      }
    });
    if (!resp.ok) return null;
    const html = await resp.text();

    const ogTitle =
      (html.match(/property=["']og:title["'][^>]*content=["']([^"']+)["']/i) || [])[1] ||
      (html.match(/<h1[^>]*>([\s\S]*?)<\/h1>/i) || [])[1] ||
      "";
    const title = stripTags(ogTitle);
    if (!title) return null;

    const ogDesc =
      (html.match(/property=["']og:description["'][^>]*content=["']([^"']+)["']/i) || [])[1] ||
      (html.match(/itemprop=["']description["'][^>]*>([\s\S]*?)<\//i) || [])[1] ||
      "";
    const description = stripTags(ogDesc).slice(0, 260) || "Проверенный рецепт с povar.ru";

    const ogImage =
      (html.match(/property=["']og:image["'][^>]*content=["']([^"']+)["']/i) || [])[1] || "";
    const imageUrl = ogImage.startsWith("//") ? `https:${ogImage}` : ogImage.trim();

    // Ingredients from schema.org microdata (with exact name + value + unit)
    const ingMatches = [...html.matchAll(/itemprop=["']recipeIngredient["'][^>]*>([\s\S]*?)<\/li>/gi)];
    const ingredients = ingMatches
      .map((m) => {
        const block = m[1];
        const nameMatch = block.match(/class=["']name["'][^>]*>([\s\S]*?)<\/span>/i);
        const valueMatch = block.match(/class=["']value["'][^>]*>([\s\S]*?)<\/span>/i);
        const unitMatch = block.match(/class=["']u-unit-name["'][^>]*>([\s\S]*?)<\/span>/i);
        if (nameMatch) {
          const name = stripTags(nameMatch[1]);
          const val = valueMatch ? stripTags(valueMatch[1]) : "";
          const unit = unitMatch ? stripTags(unitMatch[1]) : "";
          const amount = `${val} ${unit}`.trim() || "по рецепту";
          return {
            name,
            amount,
            estimatedPriceByn: estimateIngredientPriceByn(name),
            storeName: defaultStore
          };
        }
        const raw = stripTags(block);
        const parts = raw.split(/\s+[—–-]\s+/);
        const name = parts[0]?.trim() || raw;
        const amount = parts.slice(1).join(" - ").trim() || "по рецепту";
        return {
          name,
          amount,
          estimatedPriceByn: estimateIngredientPriceByn(name),
          storeName: defaultStore
        };
      })
      .filter((item) => item.name.length > 1 && item.name.length < 180)
      .slice(0, 20);

    // Steps from povar.ru detailed_step_description_big (with fallback to itemprop="text")
    let stepMatches = [...html.matchAll(/class=["']detailed_step_description_big["'][^>]*>([\s\S]*?)<\/div>/gi)];
    if (stepMatches.length === 0) {
      stepMatches = [...html.matchAll(/itemprop=["']text["'][^>]*>([\s\S]*?)<\/(?:div|p|li)>/gi)];
    }
    const steps = stepMatches
      .map((m) => stripTags(m[1]))
      .filter((s) => s.length > 6 && s.length < 900)
      .slice(0, 15);

    if (ingredients.length === 0 && steps.length === 0) return null;

    const idSlug = url.split("/").pop()?.replace(/\.html$/i, "") || `${Date.now()}`;
    return {
      id: `povar_${idSlug}`,
      title,
      description,
      cookingTimeMinutes: parseMinutes(html),
      category: guessCategory(title),
      imageUrl,
      calories: 450,
      sourceUrl: url,
      ingredients,
      steps
    };
  } catch {
    return null;
  }
}

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method === "OPTIONS") {
    return res.status(204).end();
  }

  const rawQuery = typeof req.query.q === "string" ? req.query.q.trim() : "";
  const query = rawQuery || "ужин курица";
  const limit = Math.min(Math.max(Number(req.query.limit) || 5, 1), 10);
  const page = Math.max(Number(req.query.page) || 1, 1);
  const defaultStore =
    typeof req.query.store === "string" && req.query.store.trim() ? req.query.store.trim() : "Евроопт";

  try {
    const searchUrl = `https://povar.ru/xmlsearch?query=${encodeURIComponent(query)}&page=${page}`;
    const resp = await fetch(searchUrl, {
      headers: {
        "User-Agent": USER_AGENT,
        Accept: "text/html,application/xhtml+xml"
      }
    });
    if (!resp.ok) {
      return res.status(502).json({ ok: false, error: `Сайт рецептов вернул HTTP ${resp.status}` });
    }
    const html = await resp.text();

    const foundPaths = [...html.matchAll(/href=["'](\/recipes\/[^"'?#]+\.html)["']/gi)].map((m) => m[1]);
    const uniqueUrls = [...new Set(foundPaths)]
      .filter((p) => !p.includes("comments"))
      .slice(0, limit + 2)
      .map((p) => `https://povar.ru${p}`);

    if (uniqueUrls.length === 0) {
      return res.status(200).json({ ok: true, source: "povar.ru", query, page, items: [] });
    }

    const parsed = await Promise.all(uniqueUrls.map((u) => fetchRecipePage(u, defaultStore)));
    const items = parsed.filter((r): r is RecipeResult => r !== null).slice(0, limit);

    res.setHeader("Cache-Control", "s-maxage=600, stale-while-revalidate=1200");
    return res.status(200).json({
      ok: true,
      source: "povar.ru",
      query,
      page,
      count: items.length,
      items
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Ошибка поиска рецептов";
    return res.status(502).json({ ok: false, error: message });
  }
}
