import React, { useEffect, useState } from "react";

const blank = { code: "", description: "", type: "FLAT", value: "", minOrder: "", minQty: "", maxDiscount: "", newCustomersOnly: false, oncePerCustomer: true, usageLimit: "", toyIds: "", expiresAt: "", active: true, showPublic: true };

/** Admin > Coupons: create codes such as WELCOME100 (Rs 100 off for new customers) or a coupon for chosen toys only. */
export default function AdminCoupons({ call, setErr, toys = [] }) {
  const [list, setList] = useState([]);
  const [f, setF] = useState(blank);
  const [editId, setEditId] = useState(null);
  const [msg, setMsg] = useState("");
  const [pick, setPick] = useState("");

  const load = () => call("/coupons").then(setList).catch((e) => setErr(e.message));
  useEffect(() => { load(); }, []); // eslint-disable-line

  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === "checkbox" ? e.target.checked : e.target.value });
  const ids = f.toyIds.split(",").map((x) => x.trim()).filter(Boolean);
  const toyName = (id) => (toys.find((t) => String(t.id) === String(id)) || {}).name || "Toy #" + id;
  const addToy = () => { const id = pick.trim(); if (!id || ids.includes(id)) return; setF({ ...f, toyIds: [...ids, id].join(",") }); setPick(""); };
  const delToy = (id) => setF({ ...f, toyIds: ids.filter((x) => x !== id).join(",") });
  const reset = () => { setF(blank); setEditId(null); };

  async function save(e) {
    e.preventDefault(); setMsg(""); setErr("");
    try {
      const body = { ...f, value: Number(f.value), minOrder: Number(f.minOrder || 0), minQty: Number(f.minQty || 0), maxDiscount: Number(f.maxDiscount || 0), usageLimit: Number(f.usageLimit || 0) };
      await call(editId ? "/coupons/" + editId : "/coupons", { method: editId ? "PUT" : "POST", body: JSON.stringify(body) });
      setMsg(editId ? "Coupon updated." : "Coupon created. Customers can use it at checkout now.");
      reset(); load();
    } catch (x) { setErr(x.message); }
  }
  const edit = (c) => { setEditId(c.id); setMsg(""); setF({ ...blank, ...c, value: String(c.value), minOrder: c.minOrder ? String(c.minOrder) : "", minQty: c.minQty ? String(c.minQty) : "", maxDiscount: c.maxDiscount ? String(c.maxDiscount) : "", usageLimit: c.usageLimit ? String(c.usageLimit) : "", expiresAt: (c.expiresAt || "").slice(0, 10) }); window.scrollTo(0, 0); };
  const toggle = async (c) => { try { await call("/coupons/" + c.id, { method: "PUT", body: JSON.stringify({ ...c, active: !c.active, expiresAt: (c.expiresAt || "").slice(0, 10) }) }); load(); } catch (x) { setErr(x.message); } };
  const del = async (c) => { if (!window.confirm("Delete coupon " + c.code + "?")) return; try { await call("/coupons/" + c.id, { method: "DELETE" }); load(); } catch (x) { setErr(x.message); } };
  const off = (c) => (c.type === "PERCENT" ? c.value + "%" + (c.maxDiscount ? " (max ₹" + c.maxDiscount + ")" : "") : "₹" + c.value);

  return (
    <div style={{ display: "grid", gap: 18, maxWidth: 900 }}>
      <form onSubmit={save} className="adm-card" style={{ display: "grid", gap: 14 }}>
        <div className="card-heading"><div><h3>{editId ? "Edit coupon" : "Create a coupon"}</h3>
          <p>Example: code <b>WELCOME100</b>, flat ₹100, tick "New customers only". Leave "Only for these toys" empty to apply to every toy.</p></div></div>
        <div style={{ display: "grid", gap: 12, gridTemplateColumns: "repeat(auto-fit,minmax(200px,1fr))" }}>
          <label>Coupon code<input required value={f.code} onChange={(e) => setF({ ...f, code: e.target.value.toUpperCase() })} placeholder="WELCOME100" maxLength={30} /></label>
          <label>Discount type<select value={f.type} onChange={set("type")}><option value="FLAT">Flat amount (₹)</option><option value="PERCENT">Percentage (%)</option></select></label>
          <label>{f.type === "PERCENT" ? "Percent off" : "Rupees off"}<input required type="number" min="1" max={f.type === "PERCENT" ? 90 : 100000} value={f.value} onChange={set("value")} /></label>
          {f.type === "PERCENT" && <label>Maximum discount ₹ (optional)<input type="number" min="0" value={f.maxDiscount} onChange={set("maxDiscount")} /></label>}
          <label>Minimum bag amount ₹ (optional)<input type="number" min="0" value={f.minOrder} onChange={set("minOrder")} /></label>
          <label>Minimum number of toys (optional, e.g. 3 = "buy 3 or more")<input type="number" min="0" value={f.minQty} onChange={set("minQty")} /></label>
          <label>Total uses allowed (blank = unlimited)<input type="number" min="0" value={f.usageLimit} onChange={set("usageLimit")} /></label>
          <label>Last valid day (optional)<input type="date" value={f.expiresAt} onChange={set("expiresAt")} /></label>
        </div>
        <label>Text shown to customers (optional)<input value={f.description} onChange={set("description")} maxLength={200} placeholder="₹100 off for new customers" /></label>
        <div>
          <b>Only for these toys (optional)</b>
          <p style={{ margin: "4px 0" }}>{ids.length === 0 ? "Every toy in the shop." : "The discount is worked out on these toys only."}</p>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap", margin: "6px 0" }}>
            <select value={pick} onChange={(e) => setPick(e.target.value)} style={{ flex: "1 1 260px" }}>
              <option value="">Choose a toy…</option>
              {toys.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
            <button type="button" onClick={addToy} disabled={!pick}>Add toy</button>
          </div>
          <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
            {ids.map((id) => <span key={id} className="pill-status neutral">{toyName(id)} <button type="button" onClick={() => delToy(id)} aria-label="Remove" style={{ border: 0, background: "none", cursor: "pointer" }}>✕</button></span>)}
          </div>
        </div>
        <div style={{ display: "flex", gap: 18, flexWrap: "wrap" }}>
          <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={f.newCustomersOnly} onChange={set("newCustomersOnly")} style={{ width: "auto" }} />New customers only (no earlier order)</label>
          <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={f.oncePerCustomer} onChange={set("oncePerCustomer")} style={{ width: "auto" }} />One use per customer</label>
          <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={f.showPublic} onChange={set("showPublic")} style={{ width: "auto" }} />Show at checkout (customers can tap it)</label>
          <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={f.active} onChange={set("active")} style={{ width: "auto" }} />Active</label>
        </div>
        <div style={{ display: "flex", gap: 10, alignItems: "center", flexWrap: "wrap" }}>
          <button className="primary-btn" type="submit">{editId ? "Save coupon" : "Create coupon"}</button>
          {editId && <button type="button" className="ghost-btn" onClick={reset}>Cancel</button>}
          {msg && <span style={{ color: "#137a42", fontWeight: 600 }}>{msg}</span>}
        </div>
      </form>

      <div className="adm-table-wrap">
        <table className="adm-table">
          <thead><tr><th>Code</th><th>Discount</th><th>Rules</th><th>Used</th><th>Status</th><th></th></tr></thead>
          <tbody>
            {list.map((c) => (
              <tr key={c.id}>
                <td><b>{c.code}</b><small>{c.description}</small></td>
                <td>{off(c)}</td>
                <td>
                  {c.newCustomersOnly && <div>New customers only</div>}
                  {c.minOrder > 0 && <div>Min bag ₹{c.minOrder}</div>}
                  {c.minQty > 0 && <div>Buy {c.minQty} or more</div>}
                  {c.toyIds && <div>{c.toyIds.split(",").length} chosen toy(ies)</div>}
                  {c.expiresAt && <div>Until {c.expiresAt.slice(0, 10)}</div>}
                  {!c.newCustomersOnly && !c.minOrder && !c.minQty && !c.toyIds && !c.expiresAt && "—"}
                </td>
                <td>{c.used}{c.usageLimit ? " / " + c.usageLimit : ""}</td>
                <td><span className={"pill-status " + (c.active ? "good" : "bad")}>{c.active ? "Active" : "Off"}</span></td>
                <td style={{ whiteSpace: "nowrap" }}>
                  <button type="button" onClick={() => edit(c)}>Edit</button>{" "}
                  <button type="button" onClick={() => toggle(c)}>{c.active ? "Turn off" : "Turn on"}</button>{" "}
                  <button type="button" onClick={() => del(c)}>Delete</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {!list.length && <p className="adm-empty">No coupons yet. Create the first one above, for example WELCOME100.</p>}
      </div>
    </div>
  );
}
