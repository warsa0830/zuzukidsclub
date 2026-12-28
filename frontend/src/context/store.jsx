import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, me, DEFAULT_SETTINGS } from "../services/api.js";
import { etaDate, fmtEta } from "../utils/util.jsx";

const Ctx = createContext(null);
export const useStore = () => useContext(Ctx);

const RATE = { INR: ["₹", 1], USD: ["$", 0.012], EUR: ["€", 0.011], GBP: ["£", 0.0095] }; // demo rates, display only
export const MAX_PER_TOY = 3; // retail shop: at most 3 of the same toy per order
const clampCart = (c) => Object.fromEntries(Object.entries(c || {}).map(([k, v]) => [k, Math.min(MAX_PER_TOY, Number(v) || 0)]).filter(([, v]) => v > 0));
/** A bag line is keyed by the toy id, plus "~Colour" when the toy has colour options: "13" or "13~Red". */
export const keyOf = (id, color) => (color ? id + "~" + color : String(id));
export const parseKey = (k) => { const i = String(k).indexOf("~"); return i < 0 ? { id: +k, color: null } : { id: +k.slice(0, i), color: k.slice(i + 1) }; };
export const hasColors = (t) => !!(t && t.colors && t.colors.length);
/** How many of this toy (in this colour) the shop really has. */
export const stockOf = (t, color) => { if (!t) return 0; if (hasColors(t)) { const c = t.colors.find((x) => x.name === color); return c ? c.stock : 0; } return t.stock == null ? 999 : t.stock; };
const read = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } };

export function StoreProvider({ children }) {
  const [toys, setToys] = useState([]);
  const [tree, setTree] = useState([]);
  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState("");
  const [cart, setCart] = useState(() => clampCart(read("cart", {})));
  const [wish, setWish] = useState(() => read("wish", []));
  const [cur, setCurState] = useState(localStorage.getItem("cur") || "INR");
  const [user, setUser] = useState(me());
  const [drawer, setDrawer] = useState(false);
  const [loginOpen, setLoginOpen] = useState(false);
  const [done, setDone] = useState(null);
  const [settings, setSettings] = useState(DEFAULT_SETTINGS);
  const [pincode, setPincodeState] = useState(localStorage.getItem("pin") || "");
  const [pinInfo, setPinInfo] = useState(null); // { serviceable, fee, etaDays } for the pincode, null while unknown

  const bagKey = Object.entries(Object.entries(cart).reduce((m, [k, q]) => { const id = parseKey(k).id; m[id] = (m[id] || 0) + q; return m; }, {})).filter(([, q]) => q > 0).map(([id, q]) => id + ":" + q).sort().join(",");

  // toys and categories come from Spring Boot; they refresh every 30 seconds so stock stays current
  const load = useCallback(async () => {
    try {
      const [t, c] = await Promise.all([api("/api/toys"), api("/api/categories")]);
      setToys(t); setTree(c); setErr("");
      api("/api/settings").then(setSettings).catch(() => {});
    } catch { setErr("Could not load toys. Is the server running?"); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => {
    load();
    const id = setInterval(() => { if (!document.hidden) load(); }, 30000);
    return () => clearInterval(id);
  }, [load]);

  useEffect(() => localStorage.setItem("cart", JSON.stringify(cart)), [cart]);
  useEffect(() => localStorage.setItem("wish", JSON.stringify(wish)), [wish]);

  // how many of one toy are in the bag, counting all its colours together (the shop's limit of 3 is per toy)
  const toyQty = (id) => Object.entries(cart).reduce((n, [k, v]) => n + (parseKey(k).id === +id ? v : 0), 0);
  // the most of this toy-and-colour the bag may hold: the shop limit shared by all colours, and the real stock of that colour
  const capFor = (t, color, c = cart) => {
    if (!t) return MAX_PER_TOY;
    const k = keyOf(t.id, color);
    const others = Object.entries(c).reduce((n, [kk, v]) => n + (kk !== k && parseKey(kk).id === t.id ? v : 0), 0);
    return Math.max(0, Math.min(MAX_PER_TOY - others, stockOf(t, color)));
  };
  const add = (id, q = 1, color = null) => setCart((c) => {
    const t = toys.find((x) => x.id === +id);
    if (t && hasColors(t) && !color) return c; // a toy with colours needs a colour first
    const k = keyOf(id, color);
    const n = Math.min(t ? capFor(t, color, c) : MAX_PER_TOY, (c[k] || 0) + q);
    return n < 1 ? c : { ...c, [k]: n };
  });
  const setQty = (id, q, color = null) => setCart((c) => {
    const k = keyOf(id, color); const n = { ...c };
    if (q < 1) { delete n[k]; return n; }
    const t = toys.find((x) => x.id === +id);
    n[k] = Math.min(t ? capFor(t, color, c) : MAX_PER_TOY, q);
    if (n[k] < 1) delete n[k];
    return n;
  });
  const clearCart = () => setCart({});
  // stock changed (or the toy lost a colour): trim the bag so it never holds more than the shop has
  useEffect(() => {
    if (!toys.length) return;
    setCart((c) => {
      let changed = false; const n = {};
      for (const [k, v] of Object.entries(c)) {
        const { id, color } = parseKey(k); const t = toys.find((x) => x.id === id);
        if (!t) { n[k] = v; continue; }
        if (hasColors(t) !== !!color || (color && !t.colors.some((x) => x.name === color))) { changed = true; continue; }
        const nv = Math.min(v, stockOf(t, color));
        if (nv !== v) changed = true;
        if (nv > 0) n[k] = nv;
      }
      return changed ? n : c;
    });
  }, [toys]);
  const lines = useMemo(() => Object.entries(cart).map(([k, q]) => {
    const { id, color } = parseKey(k); const t = toys.find((x) => x.id === id);
    const co = t && color ? t.colors.find((x) => x.name === color) : null;
    return { t, q, color, key: k, cap: t ? capFor(t, color) : MAX_PER_TOY, img: (co && co.images && co.images[0]) || (t && t.image) };
  }).filter((l) => l.t), [cart, toys]); // eslint-disable-line
  const subtotal = lines.reduce((s, l) => s + l.t.price * l.q, 0);
  const setPincode = (v) => { const d = v.replace(/\D/g, "").slice(0, 6); localStorage.setItem("pin", d); setPincodeState(d); };
  useEffect(() => {
    if (!/^\d{6}$/.test(pincode)) { setPinInfo(null); return; }
    let live = true;
    // the server asks the courier for the date (and, if switched on, the price) of THIS bag's weight; empty bag = one typical toy
    api("/api/delivery-fee?pincode=" + pincode + (bagKey ? "&items=" + bagKey : "")).then((d) => live && setPinInfo(d)).catch(() => live && setPinInfo(null));
    return () => { live = false; };
  }, [pincode, bagKey]);
  // logged in and no pincode chosen yet: use the pincode of their latest order, so the delivery date shows without typing
  useEffect(() => {
    if (!user || /^\d{6}$/.test(pincode)) return;
    let live = true;
    api("/api/orders").then((l) => { const p = (Array.isArray(l) ? l : []).map((o) => o.pincode).find((x) => /^\d{6}$/.test(x || "")); if (live && p) setPincode(p); }).catch(() => {});
    return () => { live = false; };
  }, [user && user.id]); // eslint-disable-line
  const pinKnown = pinInfo !== null && pinInfo.pincode === pincode;
  const serviceable = !pinKnown || pinInfo.serviceable;
  const etaDays = pinKnown ? pinInfo.etaDays : null;
  const etaText = pinKnown ? (pinInfo.etaDate ? fmtEta(pinInfo.etaDate) : etaDate(pinInfo.etaDays)) : null; // "Wed, 16 Dec"
  const shipFee = pinKnown ? pinInfo.fee : settings.defaultDeliveryFee;
  const deliveryCharge = subtotal === 0 || subtotal >= settings.freeDeliveryAbove ? 0 : shipFee;
  const toggleWish = (id) => setWish((w) => (w.includes(id) ? w.filter((x) => x !== id) : [...w, id]));

  const setCur = (c) => { localStorage.setItem("cur", c); setCurState(c); };
  const money = (n) => {
    const [s, r] = RATE[cur];
    const d = cur === "INR" ? 0 : 2;
    return s + (cur === "INR" ? n : n * r).toLocaleString("en-IN", { maximumFractionDigits: d, minimumFractionDigits: d });
  };

  const saveSession = (d) => { localStorage.setItem("tok", d.token); localStorage.setItem("usr", JSON.stringify(d.user)); setUser(d.user); };
  const logout = () => {
    api("/api/auth/logout", { method: "POST" }).catch(() => {});
    localStorage.removeItem("tok"); localStorage.removeItem("usr"); setUser(null);
  };

  const value = { toys, tree, loading, err, reload: load, cart, toyQty, capFor, add, setQty, maxPerToy: MAX_PER_TOY, clearCart, lines, subtotal, settings, pincode, setPincode, pinKnown, serviceable, etaDays, etaText, shipFee, deliveryCharge, wish, toggleWish,
    cur, setCur, money, user, saveSession, logout, drawer, setDrawer, loginOpen, setLoginOpen, done, setDone };
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}
