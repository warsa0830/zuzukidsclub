import React, { useMemo, useState } from "react";

const REASON = { ONLINE_ORDER: "Online order", STORE_SALE: "Store sale", ADMIN_ADJUST: "Stock update", CANCEL_RESTOCK: "Cancelled order restock" };
const GREENS = ["#6cbf4b", "#a5d98a", "#cfe9bf", "#c4c9cf", "#9aa1a8"];
const dayKey = (d) => `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`;
const niceMax = (v) => { if (v <= 10) return 10; const p = Math.pow(10, Math.floor(Math.log10(v))); return Math.ceil(v / (p / 2)) * (p / 2); };

function Kpi({ tone, icon, label, value, sub, onGo }) {
  return (
    <div className={"sp-kpi " + tone}>
      <div className="sp-kpi-top"><span className="sp-kpi-icon">{icon}</span></div>
      <div className="sp-kpi-label">{label}</div>
      <div className="sp-kpi-row"><strong>{value}</strong><button type="button" className="sp-go" onClick={onGo} aria-label={"Open " + label}>→</button></div>
      <div className="sp-kpi-sub">{sub}</div>
    </div>
  );
}

/** The dashboard's top part: four summary cards, stock in/out chart, stock by category, recent stock movements. All from the shop's own data. */
export default function AdminOverview({ data, money, setTab }) {
  const [days, setDays] = useState(7);
  const [filter, setFilter] = useState("ALL");
  const toys = data.toys || [], logs = data.logs || [];

  const k = useMemo(() => {
    const stock = (t) => Number(t.stock) || 0;
    const inStock = toys.filter((t) => stock(t) > 0).length;
    const units = toys.reduce((n, t) => n + stock(t), 0);
    const low = toys.filter((t) => stock(t) > 0 && stock(t) <= 5).length;
    const out = toys.filter((t) => stock(t) === 0).length;
    const cost = toys.reduce((s, t) => s + stock(t) * (Number(t.costPrice) || 0), 0);
    const retail = toys.reduce((s, t) => s + stock(t) * (Number(t.price) || 0), 0);
    return { units, total: toys.length, visible: toys.filter((t) => t.active !== false).length, inStock, low, out, cost, retail };
  }, [toys]);

  // stock in (restock, cancelled order) and stock out (sales) per day
  const chart = useMemo(() => {
    const today = new Date(); today.setHours(0, 0, 0, 0);
    const list = [];
    for (let i = days - 1; i >= 0; i--) { const d = new Date(today); d.setDate(d.getDate() - i); list.push({ d, key: dayKey(d), inn: 0, out: 0 }); }
    const byKey = Object.fromEntries(list.map((x) => [x.key, x]));
    logs.forEach((l) => { const x = byKey[dayKey(new Date(l.createdAt))]; if (!x) return; if (l.delta > 0) x.inn += l.delta; else x.out += -l.delta; });
    const max = niceMax(Math.max(0, ...list.map((x) => x.inn + x.out)));
    return { list, max };
  }, [logs, days]);

  const cats = useMemo(() => {
    const m = {};
    toys.forEach((t) => { const c = t.category || "Other"; m[c] = (m[c] || 0) + 1; });
    const arr = Object.entries(m).sort((a, b) => b[1] - a[1]);
    const top = arr.slice(0, 4), rest = arr.slice(4).reduce((s, [, n]) => s + n, 0);
    if (rest > 0) top.push(["Others", rest]);
    return top;
  }, [toys]);

  const toyById = useMemo(() => Object.fromEntries(toys.map((t) => [t.id, t])), [toys]);
  const moves = logs.filter((l) => filter === "ALL" || (filter === "IN" ? l.delta > 0 : l.delta < 0)).slice(0, 8);

  // ---- chart geometry
  const W = 620, H = 230, L = 38, B = 28, T = 10, R = 6;
  const iw = W - L - R, ih = H - T - B, n = chart.list.length, slot = iw / n, bw = Math.min(34, slot * 0.55);
  const ticks = [0, 1, 2, 3, 4].map((i) => Math.round((chart.max / 4) * i));
  const y = (v) => T + ih - (v / chart.max) * ih;
  const total = Math.max(1, cats.reduce((s, [, c]) => s + c, 0));
  let acc = 0;
  const R0 = 62, C = 2 * Math.PI * R0;

  return (
    <>
      <div className="sp-kpis">
        <Kpi tone="dark" icon="⌂" label="Products in Stock" value={k.inStock} sub={`of ${k.total} products`} onGo={() => setTab("Inventory")} />
        <Kpi tone="light warn" icon="◈" label="Out of Stock" value={k.out} sub={`${k.low} more running low (5 or fewer)`} onGo={() => setTab("Inventory")} />
        <Kpi tone="light" icon="▣" label="Units in Stock" value={k.units} sub={`${k.visible} products showing in your shop`} onGo={() => setTab("Products")} />
        <Kpi tone="green" icon="₹" label="Total Inventory Value" value={money(k.cost)} sub={`at your cost · ${money(k.retail)} at selling price`} onGo={() => setTab("Inventory")} />
      </div>

      <div className="sp-row">
        <section className="sp-card">
          <div className="sp-card-head">
            <h3>Stock Movements</h3>
            <select value={days} onChange={(e) => setDays(Number(e.target.value))} aria-label="Period"><option value={7}>Last 7 days</option><option value={14}>Last 14 days</option><option value={30}>Last 30 days</option></select>
            <span className="sp-legend"><i className="in" /> Stock in <i className="out" /> Stock out</span>
          </div>
          <svg viewBox={`0 0 ${W} ${H}`} className="sp-chart" role="img" aria-label="Stock in and stock out per day">
            {ticks.map((t) => <g key={t}><line x1={L} x2={W - R} y1={y(t)} y2={y(t)} stroke="#e8ebe6" /><text x={L - 8} y={y(t) + 4} textAnchor="end" fontSize="11" fill="#6b7280">{t}</text></g>)}
            {chart.list.map((x, i) => {
              const cx = L + slot * i + slot / 2;
              const hIn = (x.inn / chart.max) * ih, hOut = (x.out / chart.max) * ih;
              return (
                <g key={x.key}>
                  <title>{x.d.toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short" })}: {x.inn} in, {x.out} out</title>
                  <rect x={cx - bw / 2} y={T + ih - hIn} width={bw} height={hIn} rx="3" fill="#6cbf4b" />
                  <rect x={cx - bw / 2} y={T + ih - hIn - hOut} width={bw} height={hOut} rx="3" fill="#cfe9bf" />
                  {(days <= 14 || i % 3 === 0) && <text x={cx} y={H - 8} textAnchor="middle" fontSize="11" fill="#6b7280">{days <= 7 ? x.d.toLocaleDateString("en-IN", { weekday: "short" }) : x.d.getDate() + "/" + (x.d.getMonth() + 1)}</text>}
                </g>
              );
            })}
          </svg>
          {logs.length === 0 && <p className="sp-empty">No stock movements yet. They appear here when toys are sold, restocked or adjusted.</p>}
        </section>

        <section className="sp-card">
          <div className="sp-card-head"><h3>Stock by Category</h3></div>
          <div className="sp-donut-wrap">
            <svg viewBox="0 0 160 160" className="sp-donut" role="img" aria-label="Products by category">
              <circle cx="80" cy="80" r={R0} fill="none" stroke="#eef0ee" strokeWidth="22" />
              {cats.map(([name, c], i) => { const len = (c / total) * C; const el = <circle key={name} cx="80" cy="80" r={R0} fill="none" stroke={GREENS[i % GREENS.length]} strokeWidth="22" strokeDasharray={`${Math.max(0, len - 2)} ${C - Math.max(0, len - 2)}`} strokeDashoffset={-acc} transform="rotate(-90 80 80)" />; acc += len; return el; })}
              <text x="80" y="78" textAnchor="middle" fontSize="26" fontWeight="700" fill="#111827">{k.total}</text>
              <text x="80" y="96" textAnchor="middle" fontSize="11" fill="#6b7280">Products</text>
            </svg>
            <ul className="sp-cats">
              {cats.map(([name, c], i) => <li key={name}><i style={{ background: GREENS[i % GREENS.length] }} /><span>{name}</span><b>{Math.round((c / total) * 100)}%</b></li>)}
            </ul>
          </div>
        </section>
      </div>

      <section className="sp-card">
        <div className="sp-card-head">
          <h3>Recent Inventory Movements</h3>
          <select value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter movements"><option value="ALL">All Movements</option><option value="IN">Stock In</option><option value="OUT">Stock Out</option></select>
        </div>
        <div className="sp-table-wrap">
          <table className="sp-table">
            <thead><tr><th>Date &amp; Time</th><th>Product</th><th>SKU</th><th>Type</th><th>Quantity</th><th>Reason</th><th>Added By</th></tr></thead>
            <tbody>
              {moves.map((l) => {
                const t = toyById[l.toyId] || {};
                const img = t.image || (t.images && t.images[0]);
                return (
                  <tr key={l.id}>
                    <td>{new Date(l.createdAt).toLocaleString("en-IN", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit", hour12: true }).replace(/\//g, "-").replace(",", "")}</td>
                    <td><span className="sp-prod"><span className="sp-thumb">{img ? <img src={img} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} /> : (t.emoji || "🧸")}</span>{l.toyName}</span></td>
                    <td>{t.sku || "—"}</td>
                    <td><span className={"sp-pill " + (l.delta > 0 ? "in" : "out")}>{l.delta > 0 ? "Stock In" : "Stock Out"}</span></td>
                    <td><b>{l.delta > 0 ? "+" : ""}{l.delta}</b></td>
                    <td>{REASON[l.reason] || l.reason}{l.ref ? <small> · {l.ref}</small> : null}</td>
                    <td>{l.byWho || "—"}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          {moves.length === 0 && <p className="sp-empty">Nothing to show yet.</p>}
        </div>
      </section>
    </>
  );
}
