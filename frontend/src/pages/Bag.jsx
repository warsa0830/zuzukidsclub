import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { api, extraDiscount, inr } from "../services/api.js";
import RewardsBar from "../components/RewardsBar.jsx";
import AddMoreToys from "../components/AddMoreToys.jsx";
import { etaDate } from "../utils/util.jsx";
import { CouponModal } from "../components/CouponCards.jsx";
import { useStore } from "../context/store.jsx";

const STATES = ["Andaman and Nicobar Islands", "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chandigarh", "Chhattisgarh", "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jammu and Kashmir", "Jharkhand", "Karnataka", "Kerala", "Ladakh", "Lakshadweep", "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Puducherry", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura", "Uttar Pradesh", "Uttarakhand", "West Bengal"];
// India Post and our list can spell a state a little differently ("&" or "NCT of Delhi"): compare in a simple form
const simple = (x) => (x || "").toLowerCase().replace(/&/g, "and").replace(/^nct of /, "").replace(/[^a-z]/g, "");
const matchState = (name) => STATES.find((x) => simple(x) === simple(name)) || "";

export default function Bag() {
  const { lines, subtotal, settings, pincode, setPincode, pinKnown, serviceable, etaDays, etaText, deliveryCharge, setQty, user, logout, setLoginOpen, clearCart, setDone, money, maxPerToy } = useStore();
  const [f, setF] = useState({ name: "", phone: "", email: "", house: "", area: "", landmark: "", city: "", state: "", paymentMethod: "ONLINE" });
  const [saved, setSaved] = useState([]);   // addresses this customer used before
  const [pick, setPick] = useState(-1);      // index of the chosen saved address, -1 = a new address
  const [editing, setEditing] = useState(false);
  const skipFill = useRef(false);            // when a saved address is chosen, keep its own city and state
  const [loc, setLoc] = useState(null); // what the pincode lookup says: { valid: true|false|null, city, state }
  useEffect(() => { // fill city and state from the pincode, and spot a pincode that does not exist
    if (!/^\d{6}$/.test(pincode)) { setLoc(null); return; }
    let live = true;
    api("/api/pincode/" + pincode).then((d) => {
      if (!live) return;
      setLoc(d);
      if (skipFill.current) { skipFill.current = false; return; }
      if (d.valid) setF((x) => ({ ...x, city: d.city || x.city, state: matchState(d.state) || x.state }));
    }).catch(() => live && setLoc(null));
    return () => { live = false; };
  }, [pincode]);
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  // ---- coupon ----
  const [cInput, setCInput] = useState("");
  const [coupon, setCoupon] = useState(null);     // { code, discount, description } once applied
  const [cMsg, setCMsg] = useState({ ok: false, text: "" });
  const [offers, setOffers] = useState([]);       // coupons the shop lists for customers to tap
  const [cBusy, setCBusy] = useState(false);
  const [cpOpen, setCpOpen] = useState(false);     // coupon tab expanded
  const [cpModal, setCpModal] = useState(false);   // "view all coupons" pop-up
  useEffect(() => { api("/api/coupons/public").then((l) => setOffers(Array.isArray(l) ? l : [])).catch(() => setOffers([])); }, [user && user.id, coupon && coupon.code]); // new-customer offers only show to new customers
  const items = Object.values(lines.reduce((m, l) => { (m[l.t.id] = m[l.t.id] || { id: l.t.id, qty: 0 }).qty += l.q; return m; }, {})); // coupons look at each toy once, all colours together
  const applyCoupon = async (code) => {
    const c = (code || cInput).trim();
    if (!c) { setCMsg({ ok: false, text: "Enter a coupon code" }); return; }
    if (!user) { setLoginOpen(true); setCMsg({ ok: false, text: "Please log in to use a coupon" }); return; }
    setCBusy(true); setCMsg({ ok: false, text: "" });
    try {
      const d = await api("/api/coupons/apply", { method: "POST", body: { code: c, items } });
      setCoupon(d); setCInput(""); setCMsg({ ok: true, text: "Coupon " + d.code + " applied" });
    } catch (e) { setCoupon(null); setCMsg({ ok: false, text: e.message }); } finally { setCBusy(false); }
  };
  const removeCoupon = () => { setCoupon(null); setCMsg({ ok: false, text: "" }); };
  const bagKey = lines.map((l) => l.key + "x" + l.q).join(",");
  useEffect(() => { // the bag changed: check the coupon again (the amount, or whether it still applies)
    if (!coupon || !user) return;
    let live = true;
    api("/api/coupons/apply", { method: "POST", body: { code: coupon.code, items } })
      .then((d) => live && setCoupon(d))
      .catch((e) => { if (live) { setCoupon(null); setCMsg({ ok: false, text: "Coupon removed: " + e.message }); } });
    return () => { live = false; };
  }, [bagKey]); // eslint-disable-line
  useEffect(() => { if (user) setF((x) => ({ ...x, name: x.name || user.name || "", email: x.email || user.email || "", phone: x.phone || user.phone || "" })); }, [user]);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const choose = (a, i) => {
    if (a.pincode !== pincode) skipFill.current = true;
    setPick(i); setEditing(false);
    setF((x) => ({ ...x, name: a.name || x.name, phone: a.phone || x.phone, house: a.house || "", area: a.area || "", landmark: a.landmark || "", city: a.city || "", state: matchState(a.state) }));
    if (a.pincode) setPincode(a.pincode);
  };
  const newAddress = () => {
    setPick(-1); setEditing(false);
    setF((x) => ({ ...x, house: "", area: "", landmark: "", city: loc && loc.valid ? loc.city || "" : "", state: loc && loc.valid ? matchState(loc.state) : "" }));
  };
  useEffect(() => { // the customer's earlier addresses, so they do not have to type them again
    if (!user) { setSaved([]); return; }
    let live = true;
    api("/api/orders/addresses").then((list) => { if (!live || !Array.isArray(list)) return; setSaved(list); if (list.length) choose(list[0], 0); }).catch(() => {});
    return () => { live = false; };
  }, [user && user.id]); // eslint-disable-line
  const showFields = saved.length === 0 || pick === -1 || editing;
  // ---- cash on delivery: the courier says whether COD works for this pincode and what its charge is ----
  const [codInfo, setCodInfo] = useState(null);
  const itemsKey = items.map((l) => l.id + ":" + l.qty).join(",");
  useEffect(() => {
    if (!/^\d{6}$/.test(pincode) || !itemsKey) { setCodInfo(null); return; }
    let live = true;
    api("/api/delivery-fee?pincode=" + pincode + "&items=" + itemsKey + "&cod=true&value=" + subtotal).then((d) => live && setCodInfo(d)).catch(() => live && setCodInfo(null));
    return () => { live = false; };
  }, [pincode, itemsKey, Math.ceil(subtotal / 500)]); // eslint-disable-line
  const codKnown = codInfo !== null && codInfo.pincode === pincode;
  const codOk = !codKnown || codInfo.codAvailable !== false;
  useEffect(() => { if (!codOk) setF((x) => (x.paymentMethod === "COD" ? { ...x, paymentMethod: "ONLINE" } : x)); }, [codOk]);

  if (lines.length === 0) {
    return (
      <section className="bagwrap">
        <div className="empty">
          <p style={{ fontSize: "1.2rem" }}><b>Your bag is currently empty.</b></p>
          <p>Before you proceed to checkout, add some toys to your bag. You will find lots of interesting toys on our Shop page.</p>
          <Link className="btn" to="/shop">Return to shop</Link>
        </div>
      </section>
    );
  }

  const dl = deliveryCharge;
  const disc = extraDiscount(subtotal, settings);
  const cdisc = coupon ? coupon.discount : 0;
  const codShown = settings.codChargeEnabled ? (codKnown ? Number(codInfo.codFee) || 0 : Number(settings.codCharge) || 0) : 0; // the courier's COD charge for this pincode (or the fixed amount), see admin Settings
  const codFee = f.paymentMethod === "COD" ? codShown : 0;
  const grand = subtotal - disc - cdisc + dl + codFee;
  const n = lines.reduce((a, l) => a + l.q, 0);
  const payLabel = f.paymentMethod === "COD" ? "Place order (pay on delivery)" : "Pay " + inr(grand);

  const pay = async () => {
    setErr("");
    if (!/^\d{6}$/.test(pincode)) { setErr("Enter your 6-digit delivery pincode"); return; }
    if (!serviceable) { setErr("Sorry, we do not deliver to this pincode yet"); return; }
    if (loc && loc.valid === false) { setErr("We could not find this pincode. Please check it."); return; }
    if (!/^[6-9]\d{9}$/.test(f.phone.trim())) { setErr("Enter a 10-digit mobile number"); return; }
    if (f.house.trim().length < 2) { setErr("Enter your flat / house number and building"); return; }
    // (a saved address from an older order has its whole line in the first box and may have no area, so it is not checked here)
    if (pick < 0 && f.area.trim().length < 3) { setErr("Enter your area, street or colony"); return; }
    if (f.city.trim().length < 2) { setErr("Enter your city"); return; }
    if (!f.state) { setErr("Choose your state"); return; }
    const address = [f.house.trim(), f.area.trim(), f.landmark.trim() ? "Near " + f.landmark.trim() : ""].filter(Boolean).join(", ");
    setBusy(true);
    try {
      const d = await api("/api/orders", { method: "POST", body: { name: f.name, phone: f.phone.trim(), email: f.email, address, city: f.city.trim(), state: f.state, pincode, house: f.house.trim(), area: f.area.trim(), landmark: f.landmark.trim(), paymentMethod: f.paymentMethod, couponCode: coupon ? coupon.code : null, items: lines.map((l) => ({ id: l.t.id, qty: l.q, color: l.color })) } });
      clearCart();
      if (d.paymentUrl) { window.location.href = d.paymentUrl; return; }
      setDone(d);
    } catch (e) {
      if (e.status === 401) { logout(); setLoginOpen(true); setErr("Please log in again."); } else setErr(e.message);
    } finally { setBusy(false); }
  };

  return (
    <section className="bagwrap">
      <div className="steps"><b>1 Shopping bag</b><span>›</span><b>2 Checkout</b><span>›</span><span>3 Order complete</span></div>
      <div>
        <h2 className="plain" style={{ textAlign: "left", marginBottom: 14 }}>Your Bag ({n})</h2>
        <RewardsBar subtotal={subtotal} />
        {lines.map((l) => (
          <div className="bi" key={l.key}>
            <Link to={`/toy/${l.t.id}`} className="bimg"><span>{l.t.emoji}</span>{l.img && <img src={l.img} alt={l.t.name} referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</Link>
            <div>
              <Link to={`/toy/${l.t.id}`} style={{ color: "inherit", textDecoration: "none" }}><b>{l.t.name}</b></Link>{l.color && <span className="clr"> · {l.color}</span>}<br />
              <span className="age">Ages {l.t.min}–{l.t.max} · {money(l.t.price)} each</span><br />
              <span className="qty"><button aria-label="Less" onClick={() => setQty(l.t.id, l.q - 1, l.color)}>−</button> {l.q} <button aria-label="More" disabled={l.q >= l.cap} title={l.q >= l.cap ? (l.cap < maxPerToy ? "No more in stock" : "Maximum " + maxPerToy + " of each toy") : ""} onClick={() => setQty(l.t.id, l.q + 1, l.color)}>+</button></span>
              <button className="link" onClick={() => setQty(l.t.id, 0, l.color)}>Remove</button>
            </div>
            <b>{inr(l.t.price * l.q)}</b>
          </div>
        ))}
        <AddMoreToys />
      </div>
      <aside className="sum">
        <h3>Order summary</h3>
        <div className="r"><span>Items total</span><span>{inr(subtotal)}</span></div>
        {disc > 0 && <div className="r disc"><span>Extra discount</span><span>− {inr(disc)}</span></div>}
        {coupon && <div className="r disc"><span>Coupon {coupon.code} <button type="button" className="cprm" onClick={removeCoupon} aria-label="Remove coupon">✕</button></span><span>− {inr(cdisc)}</span></div>}
        <div className="r"><span>Delivery charges</span><span>{dl ? inr(dl) : "FREE"}</span></div>
        {codFee > 0 && <div className="r"><span>Cash on delivery charge</span><span>{inr(codFee)}</span></div>}
        {dl > 0 && !pinKnown && <p className="hint">Enter your delivery pincode below to see the exact delivery charge</p>}
        {dl ? <p className="hint">Add {inr(settings.freeDeliveryAbove - subtotal)} more to get free delivery</p> : <p className="hint ok">🎉 You get free delivery</p>}
        <div className="r tot"><span>Total payable</span><span>{inr(grand)}</span></div>
        <h3 style={{ marginTop: 20 }}>Delivery pincode</h3>
        <label className="pin" style={{ marginTop: 0 }}>
          <input value={pincode} onChange={(e) => setPincode(e.target.value.replace(/\D/g, "").slice(0, 6))} inputMode="numeric" maxLength={6} autoComplete="postal-code" placeholder="Enter your 6-digit pincode" aria-label="Delivery pincode" />
        </label>
        {loc && loc.valid === false && <p className="hint bad">We could not find pincode {pincode}. Please check it.</p>}
        {loc && loc.valid && <p className="hint ok">✓ Pincode {pincode}: {[loc.city, loc.state].filter(Boolean).join(", ")}</p>}
        {!serviceable && <p className="hint bad">Sorry, no courier delivers to this pincode yet. Please try another address.</p>}
        {serviceable && pinKnown && etaDays != null && <p className="hint ok">🚚 Delivery by <b>{etaText}</b></p>}
        {user ? (
          <>
            <h3 style={{ marginTop: 20 }}>Delivery address</h3>
            <form onSubmit={(e) => { e.preventDefault(); pay(); }}>
              <label>Full name<input value={f.name} onChange={set("name")} autoComplete="name" required /></label>
              <div className="two">
                <label>Mobile<input value={f.phone} onChange={set("phone")} inputMode="numeric" maxLength={10} autoComplete="tel-national" required /></label>
                <label>Email<input type="email" value={f.email} onChange={set("email")} autoComplete="email" required /></label>
              </div>
              {saved.length > 0 && (
                <div className="saved-addr">
                  <p style={{ margin: "14px 0 4px", fontWeight: 600 }}>Deliver to</p>
                  {saved.map((a, k) => (
                    <label key={k} className={"addr-card" + (pick === k ? " on" : "")}>
                      <input type="radio" name="addr" checked={pick === k} onChange={() => choose(a, k)} />
                      <span><b>{a.name}</b> · {a.phone}<br />{a.address}, {a.city}{a.state ? ", " + a.state : ""} {a.pincode}</span>
                    </label>
                  ))}
                  <label className={"addr-card" + (pick === -1 ? " on" : "")}>
                    <input type="radio" name="addr" checked={pick === -1} onChange={newAddress} />
                    <span><b>＋ Use a new address</b></span>
                  </label>
                  {pick >= 0 && !editing && <button type="button" className="linkish" onClick={() => setEditing(true)}>Edit this address</button>}
                </div>
              )}
              {showFields && (
                <>
              <label>Flat / House no., Building<input value={f.house} onChange={set("house")} autoComplete="address-line1" maxLength={80} placeholder="e.g. Flat 402, Sunrise Apartments" required /></label>
              <label>Area, Street, Colony<input value={f.area} onChange={set("area")} autoComplete="address-line2" maxLength={100} placeholder="e.g. MG Road, Kothrud" required /></label>
              <label>Landmark (optional)<input value={f.landmark} onChange={set("landmark")} maxLength={60} placeholder="e.g. Near City Mall" /></label>
              <div className="two">
                <label>City / District<input value={f.city} onChange={set("city")} autoComplete="address-level2" required /></label>
                <label>State
                  <select value={f.state} onChange={set("state")} autoComplete="address-level1" required>
                    <option value="">Choose state…</option>
                    {STATES.map((x) => <option key={x} value={x}>{x}</option>)}
                  </select>
                </label>
              </div>
                </>
              )}
              {loc && loc.valid && loc.state && f.state && simple(loc.state) !== simple(f.state) && <p className="hint bad">Pincode {pincode} belongs to {loc.state}. Please check your state.</p>}
              <p style={{ margin: "16px 0 0", fontWeight: 600 }}>Payment method</p>
              <label className="opt"><input type="radio" name="pm" checked={f.paymentMethod === "ONLINE"} onChange={() => setF({ ...f, paymentMethod: "ONLINE" })} /> <span>Pay online<small style={{ display: "block", opacity: 0.75 }}>Credit card · Debit card · UPI · Netbanking (secure payment page)</small></span></label>
              <label className="opt" style={codOk ? undefined : { opacity: 0.6 }}><input type="radio" name="pm" disabled={!codOk} checked={f.paymentMethod === "COD"} onChange={() => setF({ ...f, paymentMethod: "COD" })} /> Cash on delivery{!codOk ? " (not available for this pincode, please pay online)" : codShown > 0 ? " (+" + inr(codShown) + " cash on delivery charge)" : ""}</label>
              <div className="cpbox">
                <button type="button" className="cptab" aria-expanded={cpOpen} onClick={() => setCpOpen((v) => !v)}>
                  <span>{coupon ? "✅ Coupon " + coupon.code + " applied  (− " + inr(cdisc) + ")" : "🏷️ Have a coupon? Apply here"}</span><span>{cpOpen ? "⌃" : "›"}</span>
                </button>
                {cpOpen && (
                  <div className="cpbody">
                    {coupon ? (
                      <button type="button" className="btn dk" onClick={removeCoupon}>Remove coupon</button>
                    ) : (
                      <>
                        <div className="cprow">
                          <input value={cInput} onChange={(e) => setCInput(e.target.value.toUpperCase())} onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); applyCoupon(); } }} placeholder="Enter coupon code" maxLength={30} aria-label="Coupon code" autoComplete="off" />
                          <button type="button" className="btn dk" disabled={cBusy} onClick={() => applyCoupon()}>{cBusy ? "…" : "Apply"}</button>
                        </div>
                        {offers.filter((o) => !o.toyIds).length > 0 && <button type="button" className="cplink" onClick={() => setCpModal(true)}>View all coupons</button>}
                      </>
                    )}
                    {cMsg.text && <p className={"hint " + (cMsg.ok ? "ok" : "bad")}>{cMsg.text}</p>}
                  </div>
                )}
                {cpModal && <CouponModal coupons={offers.filter((o) => !o.toyIds)} onApply={(code) => { setCpOpen(true); applyCoupon(code); }} onClose={() => setCpModal(false)} />}
              </div>
              <p role="alert" style={{ color: "#c0260c", fontWeight: 600, minHeight: "1.4em" }}>{err}</p>
              <button className="pay" disabled={busy || !serviceable}>{busy ? "Please wait…" : payLabel}</button>
            </form>
            <p className="note2">🔒 Secure checkout · 🔁 Easy returns</p>
          </>
        ) : (
          <div className="loginbox">
            <h3 style={{ marginTop: 20 }}>Login to checkout</h3>
            <p>Please log in or create an account to place your order. Your bag is saved.</p>
            <button className="btn" onClick={() => setLoginOpen(true)}>Login / Register</button>
          </div>
        )}
      </aside>
    </section>
  );
}
