export const tok = () => localStorage.getItem("tok");
export const me = () => { try { return JSON.parse(localStorage.getItem("usr") || "null"); } catch { return null; } };

/** Calls the Spring Boot API. Sends the login token, sends objects as JSON, throws Error(message) on failure. */
export async function api(path, opts = {}) {
  const isForm = opts.body instanceof FormData;
  const headers = { ...(opts.body && !isForm ? { "Content-Type": "application/json" } : {}), ...(tok() ? { Authorization: "Bearer " + tok() } : {}), ...opts.headers };
  const body = opts.body && !isForm && typeof opts.body !== "string" ? JSON.stringify(opts.body) : opts.body;
  const r = await fetch(path, { ...opts, headers, body });
  let d = null;
  try { d = await r.json(); } catch { /* empty answer */ }
  if (!r.ok) { const e = new Error((d && d.message) || "Something went wrong"); e.status = r.status; throw e; }
  return d;
}

export const inr = (n) => "₹" + Number(n).toLocaleString("en-IN");
export const FREE = 999, FEE = 59; // free delivery from FREE rupees, otherwise FEE (keep in sync with OrderController.java)
export const delivery = (s) => (s === 0 || s >= FREE ? 0 : FEE);

// Extra discount settings come from the server (admin Settings page); these are only the fallback until they load.
export const DEFAULT_SETTINGS = { discountPercent: 5, discountAbove: 1499, freeDeliveryAbove: 999, defaultDeliveryFee: 59, codChargeEnabled: false, codCharge: 0, replacementDays: 7 };
export const extraDiscount = (s, cfg = DEFAULT_SETTINGS) => (cfg.discountPercent > 0 && s >= cfg.discountAbove ? Math.floor((s * cfg.discountPercent) / 100) : 0);
