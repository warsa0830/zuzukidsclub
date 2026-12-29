import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";
import { AGES, BUDGETS, ageKey, budKey, hit, matchesAgeGroup } from "../utils/util.jsx";
import PincodeBar from "../components/PincodeBar.jsx";
import ToyCard from "../components/ToyCard.jsx";

const FILTER_KEYS = ["cat", "sub", "brand", "price", "age", "off", "colour", "stock"];
const uniq = (list) => [...new Set(list.filter(Boolean))].sort();
const offOf = (t) => (Number(t.mrp) > t.price ? Math.floor((t.mrp - t.price) * 100 / t.mrp) : 0);

/** Listing page. Tick boxes on the left; everything chosen is kept in the address, so a link can be shared. */
export default function Shop() {
  const { toys, tree, err, loading } = useStore();
  const [sp, setSp] = useSearchParams();
  const [open, setOpen] = useState(false);
  const [sort, setSort] = useState("feat");
  const q = (sp.get("q") || "").trim();
  const view = sp.get("view");
  const hot = view === "trending";
  const [bestIds, setBestIds] = useState([]);
  useEffect(() => { if (view === "best") api("/api/toys/bestsellers").then(setBestIds).catch(() => {}); }, [view]);
  const newIds = view === "new" ? [...toys].sort((a, b) => b.id - a.id).slice(0, 24).map((t) => t.id) : null;
  const cats = sp.getAll("cat");
  const base = toys.filter((t) => (!q || hit(t, q)) && (!hot || t.trending) && (view !== "best" || bestIds.includes(t.id)) && (!newIds || newIds.includes(t.id)));
  const inCats = cats.length ? base.filter((t) => cats.includes(t.category)) : base;

  const groups = [
    ["cat", "Category", tree.map((c) => [c.name, c.name, (t) => t.category === c.name])],
    ["sub", "Type", uniq(inCats.map((t) => t.subCategory)).map((v) => [v, v, (t) => t.subCategory === v])],
    ["brand", "Brand", uniq(base.map((t) => t.brand)).map((v) => [v, v, (t) => t.brand === v])],
    ["price", "Price", BUDGETS.slice(1).map((b) => [budKey(b), b[0], (t) => t.price >= b[1] && t.price <= b[2]])],
    ["age", "Age", AGES.slice(1).map((g) => [ageKey(g), g[0], (t) => matchesAgeGroup(t, g)])],
    ["off", "Discount", [10, 25, 40, 50].map((d) => [String(d), `${d}% or more`, (t) => offOf(t) >= d])],
    ["colour", "Colour", uniq(base.flatMap((t) => (t.colors || []).map((c) => c.name))).map((v) => [v, v, (t) => (t.colors || []).some((c) => c.name === v)])],
    ["stock", "Availability", [["1", "In stock only", (t) => t.stock > 0]]],
  ];
  // a toy passes a group when nothing is ticked there, or it matches any ticked box
  const passes = (t, skip) => groups.every(([key, , opts]) => {
    const on = opts.filter((o) => sp.getAll(key).includes(o[0]));
    return key === skip || !on.length || on.some((o) => o[2](t));
  });
  let list = base.filter((t) => passes(t));
  const by = { lo: (a, b) => a.price - b.price, hi: (a, b) => b.price - a.price, new: (a, b) => b.id - a.id, off: (a, b) => offOf(b) - offOf(a) }[sort];
  if (by) list = [...list].sort(by);
  else if (newIds) list = [...list].sort((a, b) => b.id - a.id);

  const toggle = (key, value) => {
    const p = new URLSearchParams(sp);
    const now = p.getAll(key);
    p.delete(key);
    (now.includes(value) ? now.filter((v) => v !== value) : [...now, value]).forEach((v) => p.append(key, v));
    if (key === "cat") p.delete("sub");
    setSp(p, { replace: true });
  };
  const clearAll = () => { const p = new URLSearchParams(sp); FILTER_KEYS.forEach((k) => p.delete(k)); setSp(p); };
  const chips = groups.flatMap(([key, , opts]) => opts.filter((o) => sp.getAll(key).includes(o[0])).map((o) => [key, o[0], o[1]]));
  const subs = sp.getAll("sub");
  const title = q ? `Results for “${q}”` : subs.length === 1 ? subs[0] : cats.length === 1 ? cats[0] : view === "best" ? "Best sellers" : view === "new" ? "New arrivals" : hot ? "Trending toys" : "All toys";
  const n = list.length, word = n === 1 ? "toy" : "toys";

  useEffect(() => {
    document.body.classList.toggle("fopen", open);
    return () => document.body.classList.remove("fopen");
  }, [open]);

  return (
    <section className="listing">
      <p className="crumbs"><Link to="/">Home</Link> › <Link to="/shop">Toys</Link>{cats.length === 1 && <> › {cats[0]}</>}</p>
      <div className="shopcols">
        <div id="fveil" onClick={() => setOpen(false)} />
        <aside id="fdrawer" aria-label="Filters">
          <PincodeBar />
          <div className="fhead"><b>Filter by</b><button className="lclear" onClick={clearAll}>Clear all</button></div>
          <div className="fbody">
            {groups.map(([key, label, opts]) => {
              const rows = opts.map((o) => [o, base.filter((t) => passes(t, key) && o[2](t)).length]).filter(([o, c]) => c > 0 || sp.getAll(key).includes(o[0]));
              if (!rows.length) return null;
              return (
                <details key={key} className="lgroup" open>
                  <summary>{label}</summary>
                  <div>{rows.map(([o, c]) => (
                    <label key={o[0]}><input type="checkbox" checked={sp.getAll(key).includes(o[0])} onChange={() => toggle(key, o[0])} /> {o[1]} <small>({c})</small></label>
                  ))}</div>
                </details>
              );
            })}
          </div>
          <div className="ffoot"><button className="btn" onClick={() => setOpen(false)}>Show {n} {word}</button></div>
        </aside>
        <div>
          <div className="lhead">
            <h1>{title} <small>({n} {word})</small></h1>
            <button className="fbtn" onClick={() => setOpen(true)}>☰ Filters {chips.length > 0 && `(${chips.length})`}</button>
            <select aria-label="Sort toys" value={sort} onChange={(e) => setSort(e.target.value)}>
              <option value="feat">Sort by: Popular</option><option value="new">Newest first</option><option value="lo">Price: low to high</option><option value="hi">Price: high to low</option><option value="off">Biggest discount</option>
            </select>
          </div>
          <div id="fchips">{chips.map(([k, v, label]) => <button key={k + v} className="fchip" onClick={() => toggle(k, v)}>{label} ✕</button>)}</div>
          {err && <p style={{ color: "#c0260c", fontWeight: 600 }}>{err}</p>}
          <div className="grid">
            {n === 0 ? <p className="empty">{loading ? "Loading toys…" : "No toys match. Untick a filter or try another search."}</p> : list.map((t) => <ToyCard key={t.id} toy={t} />)}
          </div>
        </div>
      </div>
    </section>
  );
}
