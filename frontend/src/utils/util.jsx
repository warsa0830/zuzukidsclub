export const AGES = [["All ages", 0, 99], ["0–12 months", 0, 1], ["1–3 years", 1, 3], ["3–5 years", 3, 5], ["5–8 years", 5, 8], ["8–14 years", 8, 14], ["14+ years", 14, 99]];
export const BUDGETS = [["Any price", 0, 1e9], ["Under ₹300", 0, 299], ["Under ₹500", 0, 499], ["Under ₹700", 0, 699], ["Under ₹1,000", 0, 999], ["Under ₹1,500", 0, 1499], ["₹1,000 – ₹1,999", 1000, 1999], ["₹2,000 & above", 2000, 1e9]];
export const ageKey = (g) => g[1] + "-" + g[2];

// Age groups are treated as half-open ranges (for example 1–3 means 1 <= age < 3)
// so a toy for 1–3 years is not also shown in the 0–12 months group.
export function matchesAgeGroup(toy, group) {
  const [, groupMin, groupMax] = group;
  const min = Number(toy.min ?? toy.minAge ?? 0);
  const max = Number(toy.max ?? toy.maxAge ?? 99);
  if (!Number.isFinite(min) || !Number.isFinite(max) || max < min) return false;
  if (min === max) return min >= groupMin && min < groupMax;
  return min < groupMax && max > groupMin;
}
export const budKey = (b) => b[1] + "-" + (b[2] >= 1e9 ? "up" : b[2]);

/** Search words, plus price phrases such as "under 1000", "car below ₹500" or "above 700". */
export const hit = (t, s) => {
  let text = s.toLowerCase().replace(/(\d),(?=\d)/g, "$1");
  let ok = true;
  text = text.replace(/\b(under|below|less than|upto|up to|within|above|over)\s*(?:₹|rs\.?|inr)?\s*(\d{2,})\b/g, (_, word, n) => {
    const max = Number(n), price = Number(t.price);
    ok = ok && (word === "above" || word === "over" ? price > max : word === "under" || word === "below" || word === "less than" ? price < max : price <= max);
    return " ";
  });
  const w = text.split(/\s+/).filter((x) => x && !["toy", "toys", "product", "products", "price", "of"].includes(x));
  const h = (t.name + " " + t.category + " " + (t.subCategory || "") + " " + (t.description || "") + " " + (t.features || []).join(" ")).toLowerCase();
  return ok && w.every((x) => h.includes(x));
};

/** Biggest real discount (MRP against selling price) in a list of toys, 0 if none. */
export const maxOff = (list) => Math.max(0, ...list.map((t) => (Number(t.mrp) > t.price ? Math.floor((t.mrp - t.price) * 100 / t.mrp) : 0)));

export function ytEmbed(u) {
  const m = (u || "").match(/(?:youtube\.com\/watch\?v=|youtu\.be\/|youtube\.com\/embed\/|youtube\.com\/shorts\/)([\w-]{11})/);
  return m ? `https://www.youtube-nocookie.com/embed/${m[1]}` : null;
}

/** Links saved in the admin page may use the old page names (shop.html). Turn them into routes of the React app. */
export function fixLink(u) {
  u = (u || "").trim();
  if (!u) return "";
  if (/^https:\/\//i.test(u)) return u;
  if (u.startsWith("//") || !/^[A-Za-z0-9_.\/?=&%#~-]+$/.test(u)) return "";
  return u.replace(/^\/?shop\.html/, "/shop").replace(/^\/?toy\.html\?id=/, "/toy/").replace(/^\/?index\.html/, "/")
    .replace(/^\/?(about|contact|orders|wishlist|bag|login|terms)\.html/, "/$1").replace(/^\/?bulk-enquiry\.html/, "/bulk-enquiry")
    .replace(/^(?!\/)/, "/");
}

const I = (p) => <svg viewBox="0 0 24 24" aria-hidden="true">{p}</svg>;
export const IcSearch = () => I(<><circle cx="11" cy="11" r="7" /><path d="M21 21l-4.3-4.3" /></>);
export const IcHeart = () => I(<path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" />);
/** "Tue, 16 Dec": the date we expect to deliver, today plus the delivery days. */
export const etaDate = (days) => {
  const d = new Date();
  d.setDate(d.getDate() + Math.max(0, Number(days) || 0));
  return d.toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short" });
};
/** "2026-12-16" (a date from the server) -> "Wed, 16 Dec". */
export const fmtEta = (iso) => {
  const d = new Date(String(iso) + "T00:00:00");
  return isNaN(d) ? "" : d.toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short" });
};
/** "Sat, 20 Dec, 11:59 pm": a moment (from the server) shown in the visitor's own time. */
export const fmtWhen = (iso) => {
  const d = new Date(iso);
  return isNaN(d) ? "" : d.toLocaleString("en-IN", { weekday: "short", day: "numeric", month: "short", hour: "numeric", minute: "2-digit", hour12: true });
};
export const IcCart = () => I(<><circle cx="9" cy="20.5" r="1.3" /><circle cx="18" cy="20.5" r="1.3" /><path d="M2 3h3.2l2.5 12.2a1.6 1.6 0 0 0 1.6 1.3h8.9a1.6 1.6 0 0 0 1.6-1.2L21.5 7.5H6" /></>);
export const IcBag = () => I(<><path d="M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z" /><path d="M3 6h18" /><path d="M16 10a4 4 0 0 1-8 0" /></>);
export const IcMenu = () => I(<path d="M3 6h18M3 12h18M3 18h18" />);
export const IcUser = () => I(<><circle cx="12" cy="8" r="4" /><path d="M4 21c0-4.4 3.6-7 8-7s8 2.6 8 7" /></>);
export const IcBox = () => I(<><path d="M21 8l-9-5-9 5v8l9 5 9-5z" /><path d="M3 8l9 5 9-5M12 13v8" /></>);
export const IcDash = () => I(<><rect x="3" y="3" width="18" height="18" rx="2" /><path d="M3 9h18M9 21V9" /></>);
export const IcOut = () => I(<><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" /><path d="M16 17l5-5-5-5M21 12H9" /></>);
