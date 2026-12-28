import { useState } from "react";
import { useStore } from "../context/store.jsx";

/** Small "Deliver to 411001 · Delivery by Wed, 16 Dec" line, or a box to type the pincode. Used in the cart and above the toy list. */
export default function PincodeBar({ showDate = true }) {
  const { pincode, setPincode, pinKnown, serviceable, etaText } = useStore();
  const [edit, setEdit] = useState(false);
  const [val, setVal] = useState("");
  const valid = /^\d{6}$/.test(pincode);
  const go = () => { if (/^\d{6}$/.test(val)) { setPincode(val); setEdit(false); setVal(""); } };
  if (valid && !edit) {
    return (
      <p className="pinbar">
        📍 <b>{pincode}</b>
        {showDate && pinKnown && (serviceable ? <> · 🚚 Delivery by <b>{etaText}</b></> : <span className="bad"> · we do not deliver here yet</span>)}
        {" "}<button type="button" className="cplink" onClick={() => { setEdit(true); setVal(pincode); }}>Change</button>
      </p>
    );
  }
  return (
    <div className="pinbar">
      <span>📍 Enter pincode to see delivery dates</span>
      <input value={val} onChange={(e) => setVal(e.target.value.replace(/\D/g, "").slice(0, 6))} onKeyDown={(e) => { if (e.key === "Enter") go(); }} placeholder="Pincode" inputMode="numeric" aria-label="Delivery pincode" />
      <button type="button" className="btn dk" onClick={go} disabled={val.length !== 6}>Check</button>
      {valid && <button type="button" className="cplink" onClick={() => setEdit(false)}>Cancel</button>}
    </div>
  );
}
