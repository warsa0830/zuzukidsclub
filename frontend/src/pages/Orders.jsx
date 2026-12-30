import { fmtEta } from "../utils/util.jsx";
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, inr } from "../services/api.js";
import { useStore } from "../context/store.jsx";

const LABEL = { PLACED: "Order placed", PAYMENT_PENDING: "Payment pending", PAID: "Paid", SHIPPED: "Shipped", DELIVERED: "Delivered", CANCELLED: "Cancelled", RETURNED: "Returned" };
const RLABEL = { REQUESTED: "Return requested", APPROVED: "Return approved", REJECTED: "Return rejected", COMPLETED: "Return completed", WITHDRAWN: "Return withdrawn" };
const has = (text, s) => s.toLowerCase().split(/\s+/).filter(Boolean).every((w) => text.toLowerCase().includes(w));
const day = (d) => new Date(d).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });

/** Return form: pick the toys and how many, say why, send. */
function ReturnForm({ order, info, reasons, onDone, onCancel }) {
  const [qty, setQty] = useState({});
  const [reason, setReason] = useState("");
  const [note, setNote] = useState("");
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  const picked = Object.entries(qty).filter(([, n]) => n > 0);

  async function send() {
    setErr("");
    if (!picked.length) { setErr("Choose at least one toy to return."); return; }
    if (!reason) { setErr("Choose a reason."); return; }
    setBusy(true);
    try {
      await api("/api/returns", { method: "POST", body: { orderId: order.id, reason, note, items: picked.map(([toyId, n]) => ({ toyId: Number(toyId), qty: n })) } });
      onDone();
    } catch (e) { setErr(e.message); } finally { setBusy(false); }
  }
  return (
    <div className="rform">
      <b>Return toys from this order</b>
      <small>Returns are accepted until {day(info.until)}. Keep the toy, its box and parts ready.</small>
      {info.lines.map((l) => (
        <div className="rline" key={l.toyId}>
          <span>{l.name} <small>({inr(l.price)} each)</small></span>
          <select value={qty[l.toyId] || 0} onChange={(e) => setQty({ ...qty, [l.toyId]: Number(e.target.value) })}>
            {Array.from({ length: l.returnable + 1 }, (_, n) => <option key={n} value={n}>{n === 0 ? "Not returning" : `Return ${n}`}</option>)}
          </select>
        </div>
      ))}
      <select value={reason} onChange={(e) => setReason(e.target.value)}>
        <option value="">Why are you returning?</option>
        {reasons.map((r) => <option key={r.code} value={r.code}>{r.label}</option>)}
      </select>
      <textarea rows={2} maxLength={300} value={note} onChange={(e) => setNote(e.target.value)} placeholder="Tell us more (optional)" />
      {err && <p className="rerr">{err}</p>}
      <div className="ractions">
        <button className="btn" disabled={busy} onClick={send}>{busy ? "Sending…" : "Send return request"}</button>
        <button className="btn ghost" onClick={onCancel}>Close</button>
      </div>
    </div>
  );
}

/** "Wed, 16 Dec" for orders that are on their way; nothing once delivered, cancelled or unpaid. */
const expected = (o) => (["PLACED", "PAID", "SHIPPED"].includes(o.status) && o.expectedDelivery ? fmtEta(o.expectedDelivery) : "");

export default function Orders() {
  const { user, setLoginOpen, logout } = useStore();
  const [list, setList] = useState(null);
  const [ret, setRet] = useState({ returns: [], eligible: {}, reasons: [], windowDays: 7 });
  const [err, setErr] = useState("");
  const [q, setQ] = useState("");
  const [open, setOpen] = useState(null);       // the order whose details are open
  const [retOpen, setRetOpen] = useState(null); // the order whose return form is open
  const [msg, setMsg] = useState({});

  const loadReturns = () => api("/api/returns/mine").then(setRet).catch(() => {});
  useEffect(() => {
    if (!user) return;
    api("/api/orders/mine").then(setList).catch((e) => { if (e.status === 401) { logout(); setLoginOpen(true); } else setErr("Could not load your orders. Is the server running?"); });
    loadReturns();
  }, [user]); // eslint-disable-line

  if (!user) return <section className="ordwrap"><p>Please log in to see your orders.</p><button className="btn" onClick={() => setLoginOpen(true)}>Login</button></section>;
  if (err) return <section className="ordwrap"><p>{err}</p></section>;
  if (!list) return <section className="ordwrap"><p>Loading…</p></section>;
  if (!list.length) return <section className="ordwrap"><div className="empty"><p style={{ fontSize: "1.2rem" }}>You have not placed any orders yet.</p><Link className="btn" to="/shop">Start shopping</Link></div></section>;

  const shown = list.filter((o) => has([o.id, o.status, LABEL[o.status], o.paymentMethod, o.city, ...o.items.map((i) => i.name)].join(" "), q));
  const say = (id, t) => setMsg((m) => ({ ...m, [id]: t }));
  const cancelOrder = async (o) => {
    if (!window.confirm("Cancel order " + o.id + "?")) return;
    say(o.id, "");
    try { await api(`/api/orders/${encodeURIComponent(o.id)}/cancel`, { method: "POST" }); setList((l) => l.map((x) => (x.id === o.id ? { ...x, status: "CANCELLED" } : x))); }
    catch (e) { say(o.id, e.message); }
  };
  const payNow = async (o) => {
    say(o.id, "");
    try { const d = await api(`/api/orders/${encodeURIComponent(o.id)}/pay`, { method: "POST" }); window.location.href = d.paymentUrl; }
    catch (e) { say(o.id, e.message); }
  };
  const withdraw = async (r) => {
    if (!window.confirm("Withdraw this return request?")) return;
    try { await api(`/api/returns/${r.id}/withdraw`, { method: "POST" }); loadReturns(); } catch (e) { say(r.orderId, e.message); }
  };

  return (
    <section className="ordwrap">
      <h2 className="plain" style={{ textAlign: "left" }}>My Orders</h2>
      <input type="search" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search by order number, toy, status or city" style={{ maxWidth: 460, margin: "0 0 12px" }} />
      <p className="note2" style={{ margin: "0 0 8px" }}>{shown.length} order{shown.length === 1 ? "" : "s"}. Tap an order to see details{shown.length > 10 ? "; scroll for older orders" : ""}.</p>
      {shown.length === 0 && <p>No orders match your search.</p>}

      <div className="olist">
        {shown.map((o) => {
          const isOpen = open === o.id;
          const rets = ret.returns.filter((r) => r.orderId === o.id);
          const info = ret.eligible[o.id];
          const summary = o.items.map((i) => `${i.name} × ${i.qty}`).join(", ");
          return (
            <article className={"orow" + (isOpen ? " open" : "")} key={o.id}>
              <button type="button" className="orow-head" onClick={() => setOpen(isOpen ? null : o.id)} aria-expanded={isOpen}>
                <span className="o-id"><b>#{o.id}</b><small>{day(o.createdAt)}</small></span>
                <span className="o-items">{summary}{expected(o) && <small className="o-eta">🚚 Expected delivery by {expected(o)}</small>}</span>
                <span className="o-total">{inr(o.total)}</span>
                <span className={`st st-${o.status}`}>{LABEL[o.status] || o.status}</span>
                <span className="o-arrow">{isOpen ? "▲" : "▼"}</span>
              </button>

              {isOpen && (
                <div className="odet">
                  {expected(o) && <p className="r ok-eta"><span>🚚 Expected delivery by</span><span><b>{expected(o)}</b></span></p>}
                  <div className="oitems">{o.items.map((i, k) => (
                    <div className="r oitem" key={k}>
                      <span>
                        <Link className="oname" to={`/toy/${i.toyId}`} title="Open this toy">{i.name}</Link>× {i.qty}
                        {o.status === "DELIVERED" && <Link className="rvlink" to={`/toy/${i.toyId}?review=1`}>★ Rate &amp; review</Link>}
                      </span>
                      <span>{inr(i.price * i.qty)}</span>
                    </div>
                  ))}</div>
                  {o.discount > 0 && <div className="r disc"><span>Discount</span><span>− {inr(o.discount)}</span></div>}
                  <div className="r"><span>Delivery charges</span><span>{o.delivery - (o.codFee || 0) ? inr(o.delivery - (o.codFee || 0)) : "FREE"}</span></div>
                  {o.codFee > 0 && <div className="r"><span>Cash on delivery charge</span><span>{inr(o.codFee)}</span></div>}
                  <div className="r tot"><span>Total</span><span>{inr(o.total)}</span></div>
                  <p className="note2">{o.paymentMethod === "COD" ? "Cash on delivery" : o.status === "PAYMENT_PENDING" ? "Online payment pending" : o.status === "CANCELLED" ? "Online payment" : "Paid online"} · Deliver to {o.name}, {o.address}, {o.city} {o.pincode}</p>

                  {o.paymentMethod === "ONLINE" && o.status === "PAYMENT_PENDING" && <p><button className="btn paybtn" onClick={() => payNow(o)}>Pay now {inr(o.total)}</button></p>}
                  {(o.status === "PLACED" || o.status === "PAYMENT_PENDING") && <p><button className="btn ghost" onClick={() => cancelOrder(o)}>Cancel order</button></p>}
                  {msg[o.id] && <p className="rerr">{msg[o.id]}</p>}
                  {o.trackingNo && <p>🚚 {o.courierName ? o.courierName + " · " : ""}Tracking number: <b>{o.trackingNo}</b>{o.shipmentStatus ? " · " + o.shipmentStatus : ""}{o.trackUrl && <> · <a href={o.trackUrl} target="_blank" rel="noopener noreferrer">Track your parcel</a></>}</p>}
                  {o.invoiceNo && <p><a href={`/invoice.html?id=${encodeURIComponent(o.id)}`} target="_blank" rel="noopener noreferrer">View invoice {o.invoiceNo}</a></p>}

                  {rets.map((r) => (
                    <div className={`rcard rc-${r.status}`} key={r.id}>
                      <div className="rhead"><b>{RLABEL[r.status] || r.status}</b><small>Asked on {day(r.createdAt)}</small></div>
                      <div>{r.items.map((i) => `${i.name} × ${i.qty}`).join(", ")}</div>
                      <small>Reason: {r.reasonLabel}{r.note ? ` — “${r.note}”` : ""}</small>
                      {r.status === "REQUESTED" && <small>We will check your request and reply soon.</small>}
                      {r.status === "APPROVED" && <small>Approved. We will contact you to arrange the pickup of the toys.</small>}
                      {r.status === "COMPLETED" && <small>Refund of <b>{inr(r.refundAmount)}</b> done{o.paymentMethod === "ONLINE" ? " to your original payment method (the bank can take a few days)" : ""}.</small>}
                      {r.adminNote && <small>Message from us: {r.adminNote}</small>}
                      {r.status === "REQUESTED" && <button className="btn ghost" onClick={() => withdraw(r)}>Withdraw request</button>}
                    </div>
                  ))}

                  {retOpen === o.id && info
                    ? <ReturnForm order={o} info={info} reasons={ret.reasons} onCancel={() => setRetOpen(null)} onDone={() => { setRetOpen(null); loadReturns(); }} />
                    : info && <p><button className="btn ghost" onClick={() => setRetOpen(o.id)}>Return items</button> <small>until {day(info.until)}</small></p>}
                  {o.status === "DELIVERED" && !info && rets.every((r) => !["REQUESTED", "APPROVED"].includes(r.status)) && (
                    <p className="note2">Returns are accepted for {ret.windowDays} days after delivery. Need help? <Link to="/contact">Contact us</Link>.</p>
                  )}
                </div>
              )}
            </article>
          );
        })}
      </div>
    </section>
  );
}
