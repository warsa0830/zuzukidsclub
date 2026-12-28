import React, { useState } from "react";

/** Admin: type a pincode, see what the courier says (price and days) and what the customer would be shown and charged. */
export default function AdminCourierTest({ call }) {
  const [pin, setPin] = useState("");
  const [kg, setKg] = useState("0.7");
  const [res, setRes] = useState(null);
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  const run = async () => {
    setErr(""); setRes(null); setBusy(true);
    try { setRes(await call("/shipping/estimate?pincode=" + pin + "&weightKg=" + (kg || "0.7"))); } catch (e) { setErr(e.message); } finally { setBusy(false); }
  };
  return (
    <div style={{ marginTop: 14, padding: 14, border: "1px dashed #c9c6d6", borderRadius: 12 }}>
      <b>Test a pincode</b>
      <div style={{ display: "flex", gap: 8, flexWrap: "wrap", margin: "8px 0" }}>
        <input value={pin} onChange={(e) => setPin(e.target.value.replace(/\D/g, "").slice(0, 6))} placeholder="Pincode e.g. 560001" style={{ width: 170 }} />
        <input value={kg} onChange={(e) => setKg(e.target.value)} type="number" min="0.1" step="0.1" style={{ width: 110 }} aria-label="Parcel weight in kg" title="Parcel weight in kg" />
        <button type="button" onClick={run} disabled={pin.length !== 6 || busy}>{busy ? "Asking the courier…" : "Check courier price & days"}</button>
      </div>
      {err && <p style={{ color: "#c0260c" }}>{err}</p>}
      {res && !res.configured && <p>Courier shipping is not set up yet (add the Shiprocket email, password and pickup pincode). Customers see the days and charges from your pincode rules instead.</p>}
      {res && res.configured && !res.courierReachable && <p style={{ color: "#c0260c" }}>The courier did not answer (check the Shiprocket email and password). Customers see your own days and rules meanwhile.</p>}
      {res && res.courierReachable && res.couriers.length === 0 && <p>No courier delivers to this pincode.</p>}
      {res && res.couriers.length > 0 && (
        <table className="adm-table" style={{ marginTop: 6 }}>
          <thead><tr><th>Courier</th><th>Courier price</th><th>Days</th><th>Customer pays</th><th>COD charge (courier)</th><th>Customer pays on COD</th></tr></thead>
          <tbody>{res.couriers.map((c, i) => <tr key={i}><td>{c.name}</td><td>₹{c.freight}</td><td>{c.days}</td><td>₹{c.customerPays}</td><td>{c.codOffered ? "₹" + c.codCharge : "not offered"}</td><td>{c.codOffered ? "₹" + c.customerCodPays : "—"}</td></tr>)}</tbody>
        </table>
      )}
      {res && <p style={{ margin: "8px 0 0" }}><b>Customer sees:</b> delivery by {res.shownDate}{res.live ? " (from the courier)" : " (from your own days)"}, delivery charge ₹{res.shownFee}. {res.codAvailable ? "Cash on delivery charge ₹" + res.shownCodFee + " (when switched on in the COD settings above)." : "Cash on delivery is not offered for this pincode."}</p>}
    </div>
  );
}
