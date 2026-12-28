import { useEffect, useState } from "react";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";

// makes "10% off" / "₹100 off" bold inside the description
const bold = (text) => (text || "").split(/(\d+%\s*off|₹\s?\d[\d,]*\s*off|Rs\.?\s?\d[\d,]*\s*off)/i).map((p, i) => (i % 2 ? <b key={i}>{p}</b> : p));

/**
 * Coupon cards: big "10% OFF" heading, the condition on the right, the code in a dashed box
 * with a black button and a one-line description.
 *   - on the product page the button is COPY (copies the code)
 *   - at checkout pass onApply and the button is APPLY
 */
export function CouponList({ coupons, onApply, compact }) {
  const [copied, setCopied] = useState("");
  const act = async (c) => {
    if (onApply) { onApply(c.code); return; }
    try { await navigator.clipboard.writeText(c.code); } catch { /* old browser: still show the code */ }
    setCopied(c.code); setTimeout(() => setCopied(""), 1600);
  };
  if (!coupons.length) return null;
  return (
    <div className={"cpcards" + (compact ? " compact" : "")}>
      {coupons.map((c) => (
        <div className="cpcard" key={c.code}>
          <div className="cph"><span className="cpt">{c.title}</span><span className="cpl">{c.label}</span></div>
          <div className="cpcode">
            <span className="cpc">{c.code}</span>
            <button type="button" className="cpb" onClick={() => act(c)}>{onApply ? "APPLY" : copied === c.code ? "COPIED" : "COPY"}</button>
          </div>
          <p className="cpd">{bold(c.description)}</p>
        </div>
      ))}
    </div>
  );
}

/** Pop-up with every coupon (kept off the page until the customer asks to see them). */
export function CouponModal({ coupons, onApply, onClose }) {
  useEffect(() => {
    const k = (e) => { if (e.key === "Escape") onClose(); };
    document.addEventListener("keydown", k);
    return () => document.removeEventListener("keydown", k);
  }, [onClose]);
  return (
    <div className="cpmodal-bg" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div className="cpmodal" role="dialog" aria-modal="true" aria-label="Available coupons">
        <div className="cpmodal-h"><h3>Available coupons</h3><button type="button" className="cprm" onClick={onClose} aria-label="Close">✕</button></div>
        {coupons.length ? <CouponList coupons={coupons} onApply={onApply ? (code) => { onApply(code); onClose(); } : undefined} /> : <p className="hint">No coupons available right now.</p>}
      </div>
    </div>
  );
}

/** Product page: one small button; the coupons open in a pop-up. New-customer coupons are hidden from returning customers by the server. */
export default function CouponCards({ toyId }) {
  const { user } = useStore();
  const [list, setList] = useState([]);
  const [open, setOpen] = useState(false);
  useEffect(() => {
    let live = true;
    api("/api/coupons/public").then((l) => {
      if (!live || !Array.isArray(l)) return;
      setList(l.filter((c) => !c.toyIds || c.toyIds.split(",").includes(String(toyId))));
    }).catch(() => {});
    return () => { live = false; };
  }, [toyId, user && user.id]);
  if (!list.length) return null;
  return (
    <>
      <button type="button" className="cptab" onClick={() => setOpen(true)}><span>🏷️ View all coupons ({list.length})</span><span>›</span></button>
      {open && <CouponModal coupons={list} onClose={() => setOpen(false)} />}
    </>
  );
}
