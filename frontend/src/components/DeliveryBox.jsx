import { useState } from "react";
import { useStore } from "../context/store.jsx";

/** Product page: "Deliver to 411001 · Delivery by Tue, 16 Dec" worked out from the customer's pincode, plus the replacement promise. */
export default function DeliveryBox() {
  const { pincode, setPincode, pinKnown, serviceable, etaText, shipFee, settings, money } = useStore();
  const [edit, setEdit] = useState(false);
  const [val, setVal] = useState("");
  const valid = /^\d{6}$/.test(pincode);
  const check = () => { if (/^\d{6}$/.test(val)) { setPincode(val); setEdit(false); setVal(""); } };
  const rd = Number(settings.replacementDays) || 0;
  return (
    <div className="dlvbox">
      {valid && !edit ? (
        <>
          <p className="dlv-row">📍 Deliver to <b>{pincode}</b> <button type="button" className="cplink" onClick={() => { setEdit(true); setVal(pincode); }}>Change</button></p>
          {pinKnown && (serviceable
            ? <><p className="dlv-row">🚚 Delivery by <b>{etaText}</b></p><p className="dlv-row">💰 Delivery charge: <b>{shipFee > 0 ? money(shipFee) : "FREE"}</b>{settings.freeDeliveryAbove > 0 && <span className="muted"> · free on orders above {money(settings.freeDeliveryAbove)}</span>}</p></>
            : <p className="dlv-row bad">Sorry, we do not deliver to this pincode yet.</p>)}
        </>
      ) : (
        <div className="dlv-row">
          <span>📍 Check delivery date</span>
          <input value={val} onChange={(e) => setVal(e.target.value.replace(/\D/g, "").slice(0, 6))} onKeyDown={(e) => { if (e.key === "Enter") check(); }} placeholder="Enter pincode" inputMode="numeric" aria-label="Delivery pincode" />
          <button type="button" className="btn dk" onClick={check} disabled={val.length !== 6}>Check</button>
          {valid && <button type="button" className="cplink" onClick={() => setEdit(false)}>Cancel</button>}
        </div>
      )}
      {rd > 0 && <p className="dlv-row">🔁 <b>{rd}-day</b> replacement</p>}
    </div>
  );
}
