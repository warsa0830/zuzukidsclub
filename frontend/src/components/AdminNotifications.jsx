import React, { useEffect, useRef, useState } from "react";
import { inr } from "../services/api.js";

const SEEN_KEY = "adminOrdersSeenAt";
const when = (v) => (v ? new Date(v).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "");

/**
 * The bell in the admin top bar. It asks the backend every 30 seconds what needs attention and shows:
 * - orders waiting to ship (paid online, or cash on delivery), with NEW on the ones you have not seen,
 * - products that are out of stock or running low,
 * - return requests and enquiries waiting for an answer,
 * and a pop-up when a new order arrives while you are on the page.
 * onData hands the numbers to the sidebar badges.
 */
export default function AdminNotifications({ call, onData, goOrders, goStock, goTab }) {
  const [d, setD] = useState(null);
  const [open, setOpen] = useState(false);
  const [toast, setToast] = useState(null);
  const [seen, setSeen] = useState(() => localStorage.getItem(SEEN_KEY) || "");
  const known = useRef(null); // ids of the waiting orders already seen on this screen; null before the first answer

  useEffect(() => {
    if (!localStorage.getItem(SEEN_KEY)) { const now = new Date().toISOString(); localStorage.setItem(SEEN_KEY, now); setSeen(now); }
    let live = true;
    const pull = async () => {
      try {
        const n = await call("/notifications");
        if (!live) return;
        setD(n);
        if (onData) onData(n);
        const ids = new Set(n.newOrders.map((o) => o.id));
        if (known.current) {
          const fresh = n.newOrders.filter((o) => !known.current.has(o.id));
          if (fresh.length) setToast({ order: fresh[0], more: fresh.length - 1 });
        }
        known.current = ids;
      } catch { /* the next try is in 30 seconds */ }
    };
    pull();
    const t = setInterval(pull, 30000);
    return () => { live = false; clearInterval(t); };
  }, []); // eslint-disable-line

  useEffect(() => { if (!toast) return; const t = setTimeout(() => setToast(null), 12000); return () => clearTimeout(t); }, [toast]);

  const unseen = d ? d.newOrders.filter((o) => o.createdAt > seen).length : 0;
  const total = d ? unseen + d.outOfStock.length + d.returnsPending + d.enquiriesNew : 0;
  useEffect(() => {
    const base = "Admin · ZuzuKidsClub";
    document.title = total > 0 ? "(" + total + ") " + base : base;
    return () => { document.title = base; };
  }, [total]);

  const markSeen = () => { const now = new Date().toISOString(); localStorage.setItem(SEEN_KEY, now); setSeen(now); };
  const close = () => { setOpen(false); markSeen(); };
  const nothing = d && !d.newOrders.length && !d.outOfStock.length && !d.lowStock.length && !d.returnsPending && !d.enquiriesNew;

  return (
    <div className="bell-wrap">
      <button type="button" className="bell-btn" onClick={() => (open ? close() : setOpen(true))} aria-label="Notifications">
        🔔{total > 0 && <span className="bell-badge">{total > 99 ? "99+" : total}</span>}
      </button>
      {open && <div className="bell-back" onClick={close} />}
      {open && (
        <div className="bell-panel">
          <div className="bell-head"><b>Notifications</b><button type="button" onClick={close} aria-label="Close">×</button></div>
          {!d && <div className="adm-empty">Loading…</div>}
          {nothing && <div className="adm-empty">All clear. Nothing needs your attention.</div>}
          {d && d.newOrders.length > 0 && (
            <section>
              <h4>Orders waiting to ship ({d.newOrdersCount})</h4>
              {d.newOrders.slice(0, 6).map((o) => (
                <button type="button" key={o.id} className="bell-item" onClick={() => { close(); goOrders(o.id); }}>
                  <span className="bell-ic">🛒</span>
                  <span><b>#{o.id}</b> · {o.name}<small>{inr(o.total)} · {o.paymentMethod === "COD" ? "Cash on delivery" : "Paid online"} · {when(o.createdAt)}</small></span>
                  {o.createdAt > seen && <em>NEW</em>}
                </button>
              ))}
              {d.newOrdersCount > 6 && <button type="button" className="text-action" onClick={() => { close(); goTab("Orders"); }}>See all {d.newOrdersCount} orders →</button>}
            </section>
          )}
          {d && d.outOfStock.length > 0 && (
            <section>
              <h4>Out of stock ({d.outOfStock.length})</h4>
              {d.outOfStock.slice(0, 6).map((t) => (
                <button type="button" key={t.id} className="bell-item" onClick={() => { close(); goStock(t.name); }}>
                  <span className="bell-ic">⛔</span><span><b>{t.name}</b><small>0 left. Customers cannot order it.</small></span>
                </button>
              ))}
              {d.outOfStock.length > 6 && <button type="button" className="text-action" onClick={() => { close(); goTab("Inventory"); }}>See all →</button>}
            </section>
          )}
          {d && d.lowStock.length > 0 && (
            <section>
              <h4>Running low ({d.lowStock.length})</h4>
              {d.lowStock.slice(0, 6).map((t) => (
                <button type="button" key={t.id} className="bell-item" onClick={() => { close(); goStock(t.name); }}>
                  <span className="bell-ic">⚠️</span><span><b>{t.name}</b><small>Only {t.stock} left</small></span>
                </button>
              ))}
              {d.lowStock.length > 6 && <button type="button" className="text-action" onClick={() => { close(); goTab("Inventory"); }}>See all →</button>}
            </section>
          )}
          {d && (d.returnsPending > 0 || d.enquiriesNew > 0) && (
            <section>
              <h4>Waiting for your answer</h4>
              {d.returnsPending > 0 && <button type="button" className="bell-item" onClick={() => { close(); goTab("Returns"); }}><span className="bell-ic">↩</span><span><b>{d.returnsPending} return request{d.returnsPending > 1 ? "s" : ""}</b><small>Approve or reject them</small></span></button>}
              {d.enquiriesNew > 0 && <button type="button" className="bell-item" onClick={() => { close(); goTab("Enquiries"); }}><span className="bell-ic">✉</span><span><b>{d.enquiriesNew} new enquir{d.enquiriesNew > 1 ? "ies" : "y"}</b><small>Customers are waiting for a reply</small></span></button>}
            </section>
          )}
        </div>
      )}
      {toast && (
        <div className="bell-toast" role="status">
          <button type="button" className="bell-toast-x" onClick={() => setToast(null)} aria-label="Dismiss">×</button>
          <b>🛒 New order #{toast.order.id}</b>
          <span>{toast.order.name} · {inr(toast.order.total)} · {toast.order.paymentMethod === "COD" ? "Cash on delivery" : "Paid online"}{toast.more > 0 ? " (+" + toast.more + " more)" : ""}</span>
          <button type="button" className="primary-btn" onClick={() => { setToast(null); goOrders(toast.order.id); }}>Open order</button>
        </div>
      )}
    </div>
  );
}
