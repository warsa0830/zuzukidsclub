import React, { useEffect, useState } from "react";
import { api, inr } from "../services/api.js";

/** Uploads one photo or video to the server and gives back its /uploads/... link. */
export async function uploadFile(file) {
  const fd = new FormData();
  fd.append("file", file);
  const d = await api("/api/admin/upload", { method: "POST", body: fd });
  return d.url;
}

/** A button that picks a file, uploads it, and hands the new link to onDone. */
export function UploadButton({ onDone, accept = "image/*", label = "Upload", multiple = false, onError }) {
  const [busy, setBusy] = useState(false);
  async function pick(e) {
    const files = [...e.target.files];
    e.target.value = "";
    if (!files.length) return;
    setBusy(true);
    try {
      const urls = [];
      for (const f of files) urls.push(await uploadFile(f));
      onDone(multiple ? urls : urls[0]);
    } catch (err) {
      (onError || alert)(err.message);
    } finally { setBusy(false); }
  }
  return (
    <label className="ghost-btn upload-btn">
      {busy ? "Uploading…" : label}
      <input type="file" accept={accept} multiple={multiple} onChange={pick} disabled={busy} hidden />
    </label>
  );
}

/** Product photos: upload (many at once) or paste links, with previews. Works inside a <form> through the hidden field "name". */
export function ImageUploader({ name, defaultValue = [], onChange, title }) {
  const [urls, setUrls] = useState(defaultValue);
  useEffect(() => { if (onChange) onChange(urls); }, [urls]); // eslint-disable-line
  const [paste, setPaste] = useState("");
  const [err, setErr] = useState("");
  const add = (list) => setUrls((u) => [...u, ...list]);
  const move = (i, d) => setUrls((u) => { const a = [...u]; const j = i + d; if (j < 0 || j >= a.length) return a; [a[i], a[j]] = [a[j], a[i]]; return a; });
  return (
    <div className="wide img-uploader">
      <b className="field-title">{title || "Photos"} <small>(the first photo is the main one)</small></b>
      <SizeNote w={1000} h={1000} url={urls[0]} what="Product photo" />
      <input type="hidden" name={name} value={urls.join("\n")} />
      <div className="img-grid">
        {urls.map((u, i) => (
          <div className="img-tile" key={u + i}>
            <img src={u} alt="" />
            <span className="img-tools">
              <button type="button" onClick={() => move(i, -1)} title="Move earlier">←</button>
              <button type="button" onClick={() => move(i, 1)} title="Move later">→</button>
              <button type="button" onClick={() => setUrls(urls.filter((_, k) => k !== i))} title="Remove">×</button>
            </span>
            {i === 0 && <em>Main</em>}
          </div>
        ))}
        {!urls.length && <p className="adm-empty">No photos yet</p>}
      </div>
      <div className="img-actions">
        <UploadButton multiple label="⬆ Upload photos" onDone={add} onError={setErr} />
        <input value={paste} onChange={(e) => setPaste(e.target.value)} placeholder="…or paste a https:// photo link" />
        <button type="button" className="ghost-btn" onClick={() => { if (/^(https:\/\/|\/uploads\/)/.test(paste.trim())) { add([paste.trim()]); setPaste(""); setErr(""); } else setErr("The link must start with https://"); }}>Add link</button>
      </div>
      {err && <small className="danger">{err}</small>}
    </div>
  );
}

/** One video: upload an MP4/WEBM or paste a link (YouTube works). */
export function VideoField({ name, defaultValue = "" }) {
  const [v, setV] = useState(defaultValue);
  const [err, setErr] = useState("");
  return (
    <label className="wide">Product video (optional)
      <span className="img-actions">
        <input name={name} value={v} onChange={(e) => setV(e.target.value)} placeholder="Upload an MP4, or paste a https:// / YouTube link" />
        <UploadButton accept="video/mp4,video/webm" label="⬆ Upload video" onDone={setV} onError={setErr} />
      </span>
      {err && <small className="danger">{err}</small>}
    </label>
  );
}

const shortDate = (s) => new Date(s + "T00:00:00").toLocaleDateString("en-IN", { day: "numeric", month: "short" });

/** Revenue bars for each day, drawn with plain SVG (no chart library needed). */
function BarChart({ days }) {
  const W = 640, H = 190, padL = 46, padB = 24, padT = 10;
  const max = Math.max(1, ...days.map((d) => d.revenue));
  const bw = (W - padL) / days.length;
  const y = (v) => padT + (H - padT - padB) * (1 - v / max);
  const ticks = [0, 0.5, 1].map((t) => Math.round(max * t));
  return (
    <svg viewBox={`0 0 ${W} ${H}`} className="sales-chart" role="img" aria-label="Revenue per day">
      {ticks.map((t) => (
        <g key={t}>
          <line x1={padL} x2={W} y1={y(t)} y2={y(t)} stroke="#e8ebf2" />
          <text x={padL - 6} y={y(t) + 3} textAnchor="end" fontSize="9" fill="#8792a5">{t >= 1000 ? Math.round(t / 100) / 10 + "k" : t}</text>
        </g>
      ))}
      {days.map((d, i) => (
        <rect key={d.date} x={padL + i * bw + bw * 0.15} width={Math.max(1, bw * 0.7)} y={y(d.revenue)} height={Math.max(d.revenue ? 2 : 0, H - padB - y(d.revenue))} rx="2" fill="#4668e8">
          <title>{shortDate(d.date)}: {inr(d.revenue)} · {d.orders} order{d.orders === 1 ? "" : "s"}</title>
        </rect>
      ))}
      {[0, Math.floor((days.length - 1) / 2), days.length - 1].filter((v, i, a) => a.indexOf(v) === i).map((i) => (
        <text key={i} x={padL + i * bw + bw / 2} y={H - 8} textAnchor="middle" fontSize="9" fill="#8792a5">{shortDate(days[i].date)}</text>
      ))}
    </svg>
  );
}

/** The first thing the admin sees: sales chart, jobs waiting, best sellers and the 60/40 profit report. */
const GREENS = ["#6cbf4b", "#a5d98a", "#cfe9bf", "#c4c9cf", "#9aa1a8"];
const niceMaxV = (v) => { if (v <= 10) return 10; const p = Math.pow(10, Math.floor(Math.log10(v))); return Math.ceil(v / (p / 2)) * (p / 2); };
const fmtK = (v) => (v >= 100000 ? (v / 100000).toFixed(v % 100000 ? 1 : 0) + "L" : v >= 1000 ? (v / 1000).toFixed(v % 1000 ? 1 : 0) + "k" : String(v));

/** Revenue per day: same green bars and axes as the stock chart. */
function SalesChart({ days }) {
  const W = 620, H = 230, L = 44, B = 28, T = 10, R = 6;
  const iw = W - L - R, ih = H - T - B, n = days.length, slot = iw / Math.max(1, n), bw = Math.max(2, Math.min(34, slot * 0.6));
  const max = niceMaxV(Math.max(0, ...days.map((d) => d.revenue)));
  const ticks = [0, 1, 2, 3, 4].map((i) => Math.round((max / 4) * i));
  const y = (v) => T + ih - (v / max) * ih;
  const every = n <= 14 ? 1 : n <= 31 ? 3 : 10;
  return (
    <svg viewBox={`0 0 ${W} ${H}`} className="sp-chart" role="img" aria-label="Revenue per day">
      {ticks.map((t) => <g key={t}><line x1={L} x2={W - R} y1={y(t)} y2={y(t)} stroke="#e8ebe6" /><text x={L - 8} y={y(t) + 4} textAnchor="end" fontSize="11" fill="#6b7280">{fmtK(t)}</text></g>)}
      {days.map((d, i) => {
        const cx = L + slot * i + slot / 2, h = (d.revenue / max) * ih;
        return (
          <g key={d.date}>
            <title>{shortDate(d.date)}: {inr(d.revenue)} · {d.orders} order{d.orders === 1 ? "" : "s"}</title>
            <rect x={cx - bw / 2} y={T + ih - h} width={bw} height={Math.max(d.revenue ? 2 : 0, h)} rx="3" fill="#6cbf4b" />
            {i % every === 0 && <text x={cx} y={H - 8} textAnchor="middle" fontSize="11" fill="#6b7280">{n <= 7 ? new Date(d.date + "T00:00:00").toLocaleDateString("en-IN", { weekday: "short" }) : shortDate(d.date)}</text>}
          </g>
        );
      })}
    </svg>
  );
}

/** Which categories sell the most: donut of revenue share, biggest first. */
function SalesByCategory({ cats }) {
  const total = Math.max(1, cats.reduce((t, c) => t + c.revenue, 0));
  const R0 = 62, C = 2 * Math.PI * R0;
  let acc = 0;
  const top = cats[0];
  return (
    <>
      {cats.length === 0 ? <p className="sp-empty">No sales in this period yet.</p> : (
        <>
          <div className="sp-donut-wrap">
            <svg viewBox="0 0 160 160" className="sp-donut" role="img" aria-label="Sales by category">
              <circle cx="80" cy="80" r={R0} fill="none" stroke="#eef0ee" strokeWidth="22" />
              {cats.map((c, i) => { const len = (c.revenue / total) * C; const el = <circle key={c.category} cx="80" cy="80" r={R0} fill="none" stroke={GREENS[Math.min(i, GREENS.length - 1)]} strokeWidth="22" strokeDasharray={`${Math.max(0, len - 2)} ${C - Math.max(0, len - 2)}`} strokeDashoffset={-acc} transform="rotate(-90 80 80)" />; acc += len; return el; })}
              <text x="80" y="78" textAnchor="middle" fontSize="19" fontWeight="700" fill="#111827">{"₹" + fmtK(total)}</text>
              <text x="80" y="96" textAnchor="middle" fontSize="11" fill="#6b7280">Sales</text>
            </svg>
            <ul className="sp-cats">
              {cats.slice(0, 5).map((c, i) => <li key={c.category}><i style={{ background: GREENS[Math.min(i, GREENS.length - 1)] }} /><span>{c.category}</span><b>{Math.round((c.revenue / total) * 100)}%</b></li>)}
            </ul>
          </div>
          <p className="sp-top">🏆 Highest selling: <b>{top.category}</b> · {inr(top.revenue)}{top.qty ? ` · ${top.qty} sold` : ""}</p>
        </>
      )}
    </>
  );
}

export function Dashboard({ call, setTab, setErr, middle }) {
  const [days, setDays] = useState(30);
  const [s, setS] = useState(null);
  const [pf, setPf] = useState(null);
  useEffect(() => {
    let live = true;
    setS(null); setPf(null);
    call("/profit?days=" + days).then((d) => live && setPf(d)).catch(() => {});
    call("/stats?days=" + days).then((d) => live && setS(d)).catch((e) => setErr(e.message));
    return () => { live = false; };
  }, [days]);

  const select = (
    <select value={days} onChange={(e) => setDays(Number(e.target.value))} aria-label="Period">
      <option value={7}>Last 7 days</option><option value={14}>Last 14 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option>
    </select>
  );
  if (!s) return <><section className="sp-card" style={{ marginBottom: 16 }}><div className="sp-card-head"><h3>Sales</h3>{select}</div><p className="sp-empty">Loading…</p></section>{middle}</>;

  const a = s.actions;
  const todo = [
    ["📦", a.toShip, "orders to pack & ship", "Orders"],
    ["💳", a.paymentPending, "payments pending", "Orders"],
    ["✉️", a.newEnquiries, "new enquiries", "Enquiries"],
    ["⚠️", a.lowStock, "toys low on stock", "Inventory"],
    ["⛔", a.outOfStock, "toys out of stock", "Inventory"],
  ];
  const topMax = Math.max(1, ...s.topToys.map((t) => t.revenue));
  const pay = s.payment, payTotal = Math.max(1, pay.COD + pay.ONLINE);

  return (
    <>
      <div className="todo-row">
        {todo.map(([icon, n, label, t]) => (
          <button key={label} className={"todo-card" + (n > 0 ? " hot" : "")} onClick={() => setTab(t)}>
            <span>{icon}</span><strong>{n}</strong><small>{label}</small>
          </button>
        ))}
      </div>

      <div className="sp-row">
        <section className="sp-card">
          <div className="sp-card-head"><h3>Sales</h3>{select}<span className="sp-legend"><i className="in" /> Revenue</span></div>
          <div className="mini-metrics">
            <div><small>Revenue</small><b>{inr(s.revenue)}</b></div>
            <div><small>Orders</small><b>{s.orders}</b></div>
            <div><small>Average order</small><b>{inr(s.averageOrder)}</b></div>
            <div><small>Toys sold</small><b>{s.itemsSold}</b></div>
          </div>
          <SalesChart days={s.byDay} />
          <p className="sp-note">Paid, shipped and delivered orders (cash on delivery counts once it is shipped).</p>
        </section>
        <section className="sp-card">
          <div className="sp-card-head"><h3>Sales by Category</h3></div>
          <SalesByCategory cats={s.topCategories || []} />
        </section>
      </div>

      {middle}

      <h2 className="sp-section">Best sellers &amp; profit</h2>
      <div className="overview-grid">
        <section className="adm-card">
          <div className="card-heading"><div><h3>Best sellers</h3><p>By revenue in the last {days} days</p></div></div>
          {s.topToys.length === 0 && <p className="adm-empty">No sales in this period yet.</p>}
          {s.topToys.map((t) => (
            <div className="bar-line" key={t.name}>
              <span><b>{t.name}</b><small>{t.qty} sold · profit {inr(t.profit)}</small></span>
              <i><u style={{ width: Math.max(4, (t.revenue / topMax) * 100) + "%" }} /></i>
              <strong>{inr(t.revenue)}</strong>
            </div>
          ))}
          <h4 className="sub-title">Payment mix</h4>
          <div className="split-bar"><u style={{ width: (pay.COD / payTotal) * 100 + "%" }} /></div>
          <p className="muted">Cash on delivery {pay.COD} · Online {pay.ONLINE}</p>
        </section>

        <section className="adm-card">
          <div className="card-heading"><div><h3>Profit</h3><p>Live from your orders · last {days} days</p></div></div>
          {!pf ? <p className="adm-empty">Loading…</p> : (
            <>
              <div className="stock-line"><span>Net sales (after discounts)</span><strong style={{ color: "#29364b" }}>{inr(pf.netSales)}</strong></div>
              <div className="stock-line"><span>− Cost of toys sold</span><strong style={{ color: "#29364b" }}>{inr(pf.toyCost)}</strong></div>
              <div className="stock-line"><span><b>Gross profit</b> <small>({pf.grossMargin}% margin)</small></span><strong style={{ color: pf.grossProfit < 0 ? "#d64c54" : "#21966a" }}>{inr(pf.grossProfit)}</strong></div>
              <div className="stock-line"><span>− Shipping, packaging, payment, marketing &amp; other (after delivery collected)</span><strong style={{ color: "#29364b" }}>{inr(pf.courier + pf.packaging + pf.paymentCharges + pf.orderOther + pf.marketing + pf.other - pf.deliveryCollected)}</strong></div>
              <div className="stock-line"><span><b>Net profit</b></span><strong style={{ color: pf.netProfit < 0 ? "#d64c54" : "#21966a" }}>{inr(pf.netProfit)}</strong></div>
              {pf.linesWithoutCost > 0 && <p className="adm-alert" style={{ margin: "10px 0 0" }}>{pf.linesWithoutCost} sold item(s) have no cost price, so profit looks too high.</p>}
              <button className="primary-btn" style={{ marginTop: 12 }} onClick={() => setTab("Profit")}>Open full profit report →</button>
            </>
          )}
        </section>
      </div>
    </>
  );
}

const STATUS_FLOW = ["PLACED", "PAYMENT_PENDING", "PAID", "SHIPPED", "DELIVERED", "CANCELLED"];

const RETURN_REASONS = [["DAMAGED", "Damaged or broken"], ["DEFECTIVE", "Not working or defective"], ["WRONG_ITEM", "Wrong item received"], ["MISSING", "Missing parts or items"], ["NOT_AS_DESCRIBED", "Not as described"], ["OTHER", "Other reason"]];

/** The customer phoned or wrote to us: start a return that is already approved. See it in the Returns tab. */
function StartReturn({ order, call, setErr, onChanged }) {
  const [open, setOpen] = useState(false);
  const [qty, setQty] = useState({});
  const [reason, setReason] = useState("DAMAGED");
  const [note, setNote] = useState("");
  const [done, setDone] = useState(false);
  async function send() {
    const items = Object.entries(qty).filter(([, n]) => n > 0).map(([toyId, n]) => ({ toyId: Number(toyId), qty: n }));
    if (!items.length) { setErr("Choose the toys that are coming back."); return; }
    try { await call("/orders/" + order.id + "/return", { method: "POST", body: JSON.stringify({ orderId: order.id, reason, note, items }) }); setDone(true); onChanged(); }
    catch (e) { setErr(e.message); }
  }
  if (done) return <p className="muted">Return started and approved. Open the <b>Returns</b> tab to complete it when the toys arrive.</p>;
  if (!open) return <p><button className="ghost-btn" onClick={() => setOpen(true)}>Start a return for this order</button></p>;
  return (
    <div className="profit-box">
      <b>Start a return</b>
      {order.items.map((l) => (
        <div className="stock-line" key={l.toyId}><span>{l.name} <small>({l.qty} ordered)</small></span>
          <select value={qty[l.toyId] || 0} onChange={(e) => setQty({ ...qty, [l.toyId]: Number(e.target.value) })}>{Array.from({ length: l.qty + 1 }, (_, n) => <option key={n} value={n}>{n}</option>)}</select></div>
      ))}
      <div className="exp-row" style={{ marginTop: 8 }}>
        <label>Reason<select value={reason} onChange={(e) => setReason(e.target.value)}>{RETURN_REASONS.map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
        <label>Note<input value={note} maxLength={300} onChange={(e) => setNote(e.target.value)} /></label>
      </div>
      <button className="primary-btn" style={{ marginTop: 8 }} onClick={send}>Start return</button> <button className="ghost-btn" onClick={() => setOpen(false)}>Close</button>
    </div>
  );
}

/** Courier shipping for one order: see every courier's price, book one, print the label, track, cancel. */
function ShippingPanel({ order, call, setErr, onChanged }) {
  const [on, setOn] = useState(null); // is the courier API set up?
  const [info, setInfo] = useState({ courierName: order.courierName || "", trackingNo: order.trackingNo || "", shipmentStatus: order.shipmentStatus || "", trackUrl: order.trackUrl || "", booked: !!(order.apiShipment && order.trackingNo) });
  const [rates, setRates] = useState(null);
  const [busy, setBusy] = useState("");
  const [notes, setNotes] = useState([]);
  useEffect(() => { call("/shipping/status").then((d) => setOn(!!d.configured)).catch(() => setOn(false)); }, []); // eslint-disable-line
  const ready = order.status === "PAID" || (order.status === "PLACED" && order.paymentMethod === "COD") || (order.status === "SHIPPED" && !info.booked);
  if (on === null) return null;
  const box = (text) => <div className="profit-box" style={{ marginTop: 16 }}><b>Courier shipping</b><small className="muted">{text}</small></div>;
  if (on === false) return box("Courier shipping is not switched on yet. Add shiprocket.email, shiprocket.password and shipping.pickup-pincode to application-local.properties (or the matching environment variables) and restart the app. Then courier prices, booking, label and tracking appear here. Until then use \"Ship by hand\" below.");
  if (!info.booked && !ready) {
    if (order.status === "PAYMENT_PENDING") return box("This online order is still waiting for payment confirmation, so courier booking is closed. It opens when the order shows PAID. The payment gateway marks it PAID by itself on your live website. While testing on your own computer it cannot, so change the status to PAID in the Orders list once you have seen the payment in your Razorpay dashboard.");
    return null; // delivered, cancelled or returned: nothing to book
  }

  async function run(key, fn) {
    setBusy(key); setErr(""); setNotes([]);
    try { await fn(); } catch (e) { setErr(e.message); } finally { setBusy(""); }
  }
  const getRates = () => run("rates", async () => setRates(await call("/shipping/orders/" + order.id + "/rates")));
  const ship = (body, key) => run(key, async () => {
    const d = await call("/shipping/orders/" + order.id + "/ship", { method: "POST", body: JSON.stringify(body) });
    setInfo({ courierName: d.courierName, trackingNo: d.trackingNo, shipmentStatus: "AWB ASSIGNED", trackUrl: "", booked: true });
    setNotes(d.warnings || []); setRates(null); onChanged();
  });
  const label = () => run("label", async () => { const d = await call("/shipping/orders/" + order.id + "/label", { method: "POST" }); window.open(d.url, "_blank", "noopener"); });
  const refresh = () => run("refresh", async () => {
    const d = await call("/shipping/orders/" + order.id + "/refresh", { method: "POST" });
    setInfo((i) => ({ ...i, shipmentStatus: d.shipmentStatus || i.shipmentStatus, trackUrl: d.trackUrl || i.trackUrl })); onChanged();
  });
  const pickup = () => run("pickup", async () => { const d = await call("/shipping/orders/" + order.id + "/pickup", { method: "POST" }); setNotes([d.ok ? "Pickup requested." : "Pickup not scheduled: " + d.message]); });
  const cancel = () => { if (!window.confirm("Cancel this courier booking? The order goes back to ready-to-ship.")) return; run("cancel", async () => {
    await call("/shipping/orders/" + order.id + "/cancel", { method: "POST" });
    setInfo({ courierName: "", trackingNo: "", shipmentStatus: "", trackUrl: "", booked: false }); onChanged();
  }); };

  return (
    <div className="profit-box" style={{ marginTop: 16 }}>
      <b>Courier shipping</b>
      {info.booked ? (
        <>
          <div className="stock-line"><span>Courier</span><strong>{info.courierName}</strong></div>
          <div className="stock-line"><span>Tracking number (AWB)</span><strong>{info.trackingNo}</strong></div>
          <div className="stock-line"><span>Status</span><strong>{info.shipmentStatus || "—"}</strong></div>
          {/RTO/i.test(info.shipmentStatus || "") && <small className="muted">This parcel is coming back to you (RTO). Check the order and decide on a refund or re-ship.</small>}
          <div className="modal-actions" style={{ justifyContent: "flex-start", flexWrap: "wrap", gap: 8 }}>
            <button type="button" className="secondary-btn" disabled={!!busy} onClick={label}>{busy === "label" ? "…" : "🏷 Print label"}</button>
            <button type="button" className="ghost-btn" disabled={!!busy} onClick={refresh}>{busy === "refresh" ? "…" : "↻ Update status"}</button>
            <button type="button" className="ghost-btn" disabled={!!busy} onClick={pickup}>{busy === "pickup" ? "…" : "Schedule pickup"}</button>
            {info.trackUrl && <a className="ghost-btn" href={info.trackUrl} target="_blank" rel="noopener noreferrer">Track ↗</a>}
            {order.status !== "DELIVERED" && <button type="button" className="ghost-btn" disabled={!!busy} onClick={cancel}>{busy === "cancel" ? "…" : "Cancel shipment"}</button>}
          </div>
        </>
      ) : (
        <>
          <small className="muted">Prices come live from the courier network for {order.pincode}.</small>
          <div className="modal-actions" style={{ justifyContent: "flex-start", flexWrap: "wrap", gap: 8 }}>
            <button type="button" className="ghost-btn" disabled={!!busy} onClick={getRates}>{busy === "rates" ? "Checking…" : "Get courier rates"}</button>
            <button type="button" className="primary-btn" disabled={!!busy} onClick={() => ship({ strategy: "cheapest" }, "cheapest")}>{busy === "cheapest" ? "Booking…" : "Ship with cheapest"}</button>
            <button type="button" className="secondary-btn" disabled={!!busy} onClick={() => ship({ strategy: "fastest" }, "fastest")}>{busy === "fastest" ? "Booking…" : "Ship with fastest"}</button>
          </div>
          {rates && (rates.couriers.length === 0
            ? <small className="muted">No courier delivers to this pincode.</small>
            : <>
                <small className="muted">Parcel weight {rates.weightKg} kg{rates.cod ? " · cash on delivery" : ""}</small>
                <table className="adm-table" style={{ minWidth: 0 }}><tbody>
                  {rates.couriers.map((c) => (
                    <tr key={c.id}>
                      <td><b>{c.name}</b><br /><small>{c.surface ? "Surface" : "Air"}{c.rating ? " · ★ " + c.rating : ""}</small></td>
                      <td>{c.days ? c.days + " days" : c.etd || "—"}</td>
                      <td style={{ textAlign: "right" }}><b>{inr(c.price)}</b></td>
                      <td style={{ textAlign: "right" }}><button type="button" className="text-action" disabled={!!busy} onClick={() => ship({ courierId: c.id }, "c" + c.id)}>{busy === "c" + c.id ? "Booking…" : "Ship"}</button></td>
                    </tr>
                  ))}
                </tbody></table>
              </>)}
        </>
      )}
      {notes.map((n, k) => <small key={k} className="muted" style={{ display: "block" }}>⚠ {n}</small>)}
    </div>
  );
}

const MANUAL_COURIERS = ["Xpressbees (Surface)", "Shadowfax (Surface)", "Delhivery (Surface)", "Ekart (Surface)", "DTDC (Surface)", "Blue Dart (Surface)", "Blue Dart (Air)", "India Post Parcel"];

/** Side panel with everything about one order: address, items, tracking number, invoice. */
export function OrderDrawer({ order, call, onClose, onChanged, setErr }) {
  const [track, setTrack] = useState(order.trackingNo || "");
  const [courierSel, setCourierSel] = useState(!order.courierName ? "" : MANUAL_COURIERS.includes(order.courierName) ? order.courierName : "Other");
  const [courierOther, setCourierOther] = useState(order.courierName && !MANUAL_COURIERS.includes(order.courierName) ? order.courierName : "");
  const [trackUrl, setTrackUrl] = useState(order.trackUrl || "");
  const [charge, setCharge] = useState("");
  const [saved, setSaved] = useState(false);
  const [pr, setPr] = useState(null);
  useEffect(() => { call("/orders/" + order.id + "/profit").then(setPr).catch(() => {}); }, [order.id]); // eslint-disable-line
  async function saveTrack() {
    try { await call("/orders/" + order.id + "/tracking", { method: "PUT", body: JSON.stringify({ trackingNo: track, courierName: courierSel === "Other" ? courierOther : courierSel, trackUrl, courierCharge: charge }) }); setSaved(true); onChanged(); call("/orders/" + order.id + "/profit").then(setPr).catch(() => {}); }
    catch (e) { setErr(e.message); }
  }
  return (
    <div className="adm-modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="adm-modal order-drawer">
        <div className="modal-head"><div><h2>Order #{order.id}</h2><p>{new Date(order.createdAt).toLocaleString("en-IN")} · {order.paymentMethod} · {order.status}</p></div><button type="button" onClick={onClose}>×</button></div>
        <div className="drawer-grid">
          <div><small>Customer</small><b>{order.name}</b><span>{order.phone}</span><span>{order.email}</span></div>
          <div><small>Deliver to</small><span>{order.address}</span><span>{order.city}{order.state ? ", " + order.state : ""} – {order.pincode}</span></div>
        </div>
        <table className="adm-table" style={{ minWidth: 0 }}><tbody>
          {(order.items || []).map((i, k) => <tr key={k}><td>{i.name}</td><td>×{i.qty}</td><td style={{ textAlign: "right" }}>{inr(i.price * i.qty)}</td></tr>)}
          <tr><td colSpan="2">Items</td><td style={{ textAlign: "right" }}>{inr(order.subtotal)}</td></tr>
          {order.discount > 0 && <tr><td colSpan="2">Discount</td><td style={{ textAlign: "right" }}>−{inr(order.discount)}</td></tr>}
          <tr><td colSpan="2">Delivery</td><td style={{ textAlign: "right" }}>{order.delivery ? inr(order.delivery) : "FREE"}</td></tr>
          <tr><td colSpan="2"><b>Total</b></td><td style={{ textAlign: "right" }}><b>{inr(order.total)}</b></td></tr>
        </tbody></table>
        {order.status === "DELIVERED" && <StartReturn order={order} call={call} setErr={setErr} onChanged={onChanged} />}
        {pr && pr.counted && (
          <div className="profit-box">
            <b>Profit on this order</b>
            <div className="stock-line"><span>Sold (items − discount)</span><strong>{inr(pr.sales - pr.discount - pr.gst)}</strong></div>
            <div className="stock-line"><span>− Cost of toys</span><strong>{inr(pr.toyCost)}</strong></div>
            <div className="stock-line"><span>Gross profit</span><strong style={{ color: pr.grossProfit < 0 ? "#d64c54" : "#21966a" }}>{inr(pr.grossProfit)}</strong></div>
            <div className="stock-line"><span>+ Delivery collected</span><strong>{inr(pr.delivery)}</strong></div>
            <div className="stock-line"><span>− Courier {inr(pr.courier)}, packing {inr(pr.packaging)}, payment charge {inr(pr.paymentCharge)}{pr.otherCost > 0 ? ", other " + inr(pr.otherCost) : ""}</span><strong>{inr(pr.courier + pr.packaging + pr.paymentCharge + pr.otherCost)}</strong></div>
            <div className="stock-line"><span><b>Profit (before ads and monthly costs)</b></span><strong style={{ color: pr.profit < 0 ? "#d64c54" : "#21966a" }}>{inr(pr.profit)}</strong></div>
            <small className="muted">{pr.actual ? "Real costs entered." : "Costs are estimated. Type the real courier bill in Profit › Edit costs."}</small>
            {pr.missingCost > 0 && <small className="muted"><br />Some toys here have no cost price, so profit looks too high.</small>}
          </div>
        )}
        <ShippingPanel order={order} call={call} setErr={setErr} onChanged={onChanged} />
        <div className="profit-box" style={{ marginTop: 16 }}>
          <b>Ship by hand (any courier)</b>
          <small className="muted">Use this when you book the parcel yourself with a courier, for example one that is not on Shiprocket. The customer sees the courier and tracking number.</small>
          <label>Courier
            <select value={courierSel} onChange={(e) => { setCourierSel(e.target.value); setSaved(false); }}>
              <option value="">Choose a courier…</option>
              {MANUAL_COURIERS.map((c) => <option key={c} value={c}>{c}</option>)}
              <option value="Other">Other (type the name)</option>
            </select>
          </label>
          {courierSel === "Other" && <label>Courier name<input value={courierOther} onChange={(e) => { setCourierOther(e.target.value); setSaved(false); }} maxLength={80} placeholder="Courier name" /></label>}
          <label>Courier tracking number<input value={track} onChange={(e) => { setTrack(e.target.value); setSaved(false); }} maxLength={60} placeholder="e.g. 12345678" /></label>
          <label>Tracking link (optional)<input value={trackUrl} onChange={(e) => { setTrackUrl(e.target.value); setSaved(false); }} maxLength={300} placeholder="https://… the courier's page for this parcel" /></label>
          <label>Courier charge you paid (₹, optional)<input type="number" min="0" step="1" value={charge} onChange={(e) => { setCharge(e.target.value); setSaved(false); }} placeholder="e.g. 85" /></label>
          <small className="muted">This is your cost, not what the customer pays (the customer's delivery fee is already on the order). It replaces the estimate in the profit numbers. Leave it empty to keep the estimate.</small>
          <button className="primary-btn" onClick={saveTrack}>{saved ? "Saved ✓" : "Save courier & tracking"}</button>
        </div>
        <div className="modal-actions">
          <a className="secondary-btn" href={`/invoice.html?id=${encodeURIComponent(order.id)}`} target="_blank" rel="noopener noreferrer">🖨 Print invoice</a>
          <button className="primary-btn" onClick={onClose}>Close</button>
        </div>
      </div>
    </div>
  );
}

export function Pager({ page, setPage, total, size = 25 }) {
  const pages = Math.max(1, Math.ceil(total / size));
  if (pages <= 1) return null;
  return (
    <div className="pager">
      <button className="ghost-btn" disabled={page <= 0} onClick={() => setPage(page - 1)}>← Previous</button>
      <span>Page {Math.min(page, pages - 1) + 1} of {pages} · {total} orders</span>
      <button className="ghost-btn" disabled={page >= pages - 1} onClick={() => setPage(page + 1)}>Next →</button>
    </div>
  );
}


let colorSeq = 1;
/** Colour options of one product (like Amazon/Flipkart variants): name, colour, stock and photos for each colour. Works inside a <form> through the hidden field "name" (JSON). */
export function ColorEditor({ name = "colors", defaultValue = [] }) {
  const [rows, setRows] = useState(() => defaultValue.map((c) => ({ id: colorSeq++, name: c.name || "", hex: c.hex || "#cccccc", stock: c.stock || 0, images: c.images || [] })));
  const upd = (id, patch) => setRows((r) => r.map((x) => (x.id === id ? { ...x, ...patch } : x)));
  const total = rows.reduce((n, r) => n + (Number(r.stock) || 0), 0);
  return (
    <div className="wide color-editor">
      <b className="field-title">Colour options <small>(optional: add a colour for each version of this toy, with its own stock and photos)</small></b>
      <input type="hidden" name={name} value={JSON.stringify(rows.map(({ name: n, hex, stock, images }) => ({ name: n, hex, stock: Number(stock) || 0, images })))} />
      {rows.map((r) => (
        <div className="color-row" key={r.id}>
          <div className="color-top">
            <input type="color" value={/^#[0-9a-fA-F]{6}$/.test(r.hex) ? r.hex : "#cccccc"} onChange={(e) => upd(r.id, { hex: e.target.value })} title="Colour swatch" />
            <input value={r.name} onChange={(e) => upd(r.id, { name: e.target.value })} placeholder="Colour name, e.g. Red" maxLength={40} />
            <label className="color-stock">Stock <input type="number" min="0" value={r.stock} onChange={(e) => upd(r.id, { stock: e.target.value })} /></label>
            <button type="button" className="ghost-btn" onClick={() => setRows((x) => x.filter((y) => y.id !== r.id))}>Remove colour</button>
          </div>
          <ImageUploader name={"colorimg-" + r.id} title={"Photos of " + (r.name || "this colour")} defaultValue={r.images} onChange={(u) => upd(r.id, { images: u })} />
        </div>
      ))}
      <div className="color-foot">
        <button type="button" className="ghost-btn" onClick={() => setRows((r) => [...r, { id: colorSeq++, name: "", hex: "#e5252f", stock: 0, images: [] }])}>＋ Add a colour</button>
        {rows.length > 0 && <small>Total stock of all colours: <b>{total}</b> (the Stock box above is ignored while colours are listed)</small>}
      </div>
    </div>
  );
}

/** Headline above an upload: the size needed, and a check of the picture that is there now. */
export function SizeNote({ w, h, url, what = "Photo" }) {
  const [now, setNow] = useState(null);
  useEffect(() => {
    setNow(null);
    if (!url) return;
    const img = new Image();
    let live = true;
    img.onload = () => live && setNow([img.naturalWidth, img.naturalHeight]);
    img.src = url;
    return () => { live = false; };
  }, [url]);
  const shape = now && Math.abs(now[0] / now[1] - w / h) < 0.05;
  const ok = shape && now[0] >= w * 0.9;
  return (
    <div className="wide size-note">
      <b>{what}: required size {w} × {h} px</b>
      <small>JPG, PNG or WebP, under 5 MB (500 KB or less loads faster).</small>
      {now && <small className={ok ? "ok" : "bad"}>{ok ? "✓" : "⚠"} This picture is {now[0]} × {now[1]} px{ok ? "." : shape ? ": it is small and may look blurred." : ": the shape is different, so it may be cut or show empty sides."}</small>}
    </div>
  );
}
