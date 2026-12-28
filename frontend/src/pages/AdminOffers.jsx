import React, { useEffect, useMemo, useState } from "react";

const toLocal = (iso) => { if (!iso) return ""; const d = new Date(iso); const p = (n) => String(n).padStart(2, "0"); return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`; };
const sale = (type, value, price) => Math.min(price, Math.max(1, price - (type === "PERCENT" ? Math.floor(price * value / 100) : value)));
const blank = { title: "", discountType: "PERCENT", discountValue: "", startsAt: "", endsAt: "", toyIds: [], active: true };
const when = (iso) => (iso ? new Date(iso).toLocaleString("en-IN", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" }) : "");

/** Admin > Offers: pick the toys, the discount and the start and end time. The Offers page, the toy prices and checkout follow it automatically. */
export default function AdminOffers({ call, setErr, toys = [] }) {
  const [list, setList] = useState([]);
  const [f, setF] = useState(blank);
  const [editId, setEditId] = useState(null);
  const [msg, setMsg] = useState("");
  const [q, setQ] = useState("");
  const [cat, setCat] = useState("");

  const load = () => call("/offers").then(setList).catch((e) => setErr(e.message));
  useEffect(() => { load(); }, []); // eslint-disable-line

  const cats = useMemo(() => [...new Set(toys.map((t) => t.category).filter(Boolean))].sort(), [toys]);
  const shown = toys.filter((t) => !q || t.name.toLowerCase().includes(q.toLowerCase()) || String(t.sku || "").toLowerCase().includes(q.toLowerCase()));
  const chosen = toys.filter((t) => f.toyIds.includes(t.id));
  const val = Number(f.discountValue) || 0;
  const below = chosen.filter((t) => val > 0 && sale(f.discountType, val, t.price) < (t.costPrice || 0));

  const toggle = (id) => setF({ ...f, toyIds: f.toyIds.includes(id) ? f.toyIds.filter((x) => x !== id) : [...f.toyIds, id] });
  const addMany = (arr) => setF({ ...f, toyIds: [...new Set([...f.toyIds, ...arr.map((t) => t.id)])] });
  const reset = () => { setF(blank); setEditId(null); };

  async function save(e) {
    e.preventDefault(); setMsg(""); setErr("");
    try {
      const body = { title: f.title, discountType: f.discountType, discountValue: Number(f.discountValue), toyIds: f.toyIds.join(","), startsAt: f.startsAt ? new Date(f.startsAt).toISOString() : "", endsAt: f.endsAt ? new Date(f.endsAt).toISOString() : "", active: f.active };
      await call(editId ? "/offers/" + editId : "/offers", { method: editId ? "PUT" : "POST", body: JSON.stringify(body) });
      setMsg(editId ? "Offer updated." : "Offer saved. It shows on the Offers page and changes the toy prices from its start time until its end time.");
      reset(); load();
    } catch (x) { setErr(x.message); }
  }
  const edit = (o) => { setEditId(o.id); setMsg(""); setF({ title: o.title, discountType: o.discountType, discountValue: String(o.discountValue), startsAt: toLocal(o.startsAt), endsAt: toLocal(o.endsAt), toyIds: String(o.toyIds || "").split(",").filter(Boolean).map(Number), active: o.active }); window.scrollTo(0, 0); };
  const flip = async (o) => { try { await call("/offers/" + o.id, { method: "PUT", body: JSON.stringify({ title: o.title, discountType: o.discountType, discountValue: o.discountValue, toyIds: o.toyIds, startsAt: o.startsAt, endsAt: o.endsAt, active: !o.active }) }); load(); } catch (x) { setErr(x.message); } };
  const del = async (o) => { if (!window.confirm("Delete the offer “" + o.title + "”? The toys go back to their normal price at once.")) return; try { await call("/offers/" + o.id, { method: "DELETE" }); load(); } catch (x) { setErr(x.message); } };
  const tone = { LIVE: "good", SCHEDULED: "neutral", ENDED: "bad", OFF: "bad" };

  return (
    <div style={{ display: "grid", gap: 18, maxWidth: 940 }}>
      <form onSubmit={save} className="adm-card" style={{ display: "grid", gap: 14 }}>
        <div className="card-heading"><div><h3>{editId ? "Edit offer" : "Create an offer"}</h3>
          <p>Choose the toys, the discount and when the sale starts and ends. While it runs, those toys sell at the offer price (the normal price is crossed out), the Offers page lists them with a countdown, and checkout charges the offer price. When it ends, prices go back by themselves.</p></div></div>
        <div style={{ display: "grid", gap: 12, gridTemplateColumns: "repeat(auto-fit,minmax(200px,1fr))" }}>
          <label>Offer name<input required value={f.title} maxLength={80} onChange={(e) => setF({ ...f, title: e.target.value })} placeholder="Winter toy sale" /></label>
          <label>Discount type<select value={f.discountType} onChange={(e) => setF({ ...f, discountType: e.target.value })}><option value="PERCENT">Percentage (%)</option><option value="FLAT">Rupees off each toy (₹)</option></select></label>
          <label>{f.discountType === "PERCENT" ? "Percent off" : "Rupees off each toy"}<input required type="number" min="1" max={f.discountType === "PERCENT" ? 90 : 100000} value={f.discountValue} onChange={(e) => setF({ ...f, discountValue: e.target.value })} /></label>
          <label>Starts (blank = now)<input type="datetime-local" value={f.startsAt} onChange={(e) => setF({ ...f, startsAt: e.target.value })} /></label>
          <label>Ends<input required type="datetime-local" value={f.endsAt} onChange={(e) => setF({ ...f, endsAt: e.target.value })} /></label>
        </div>

        <div>
          <b>Toys in this offer ({f.toyIds.length} chosen)</b>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap", margin: "8px 0" }}>
            <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search toys…" style={{ flex: "1 1 200px" }} />
            <select value={cat} onChange={(e) => setCat(e.target.value)} style={{ flex: "1 1 180px" }}><option value="">All categories</option>{cats.map((c) => <option key={c} value={c}>{c}</option>)}</select>
            <button type="button" onClick={() => addMany(cat ? toys.filter((t) => t.category === cat) : shown)}>{cat ? "Add whole category" : "Add all shown"}</button>
            <button type="button" onClick={() => setF({ ...f, toyIds: [] })} disabled={!f.toyIds.length}>Clear</button>
          </div>
          <div style={{ maxHeight: 230, overflow: "auto", border: "1px solid #e6e3ee", borderRadius: 12, padding: 6 }}>
            {shown.filter((t) => !cat || t.category === cat).map((t) => (
              <label key={t.id} style={{ display: "flex", gap: 8, alignItems: "center", padding: "4px 8px" }}>
                <input type="checkbox" checked={f.toyIds.includes(t.id)} onChange={() => toggle(t.id)} style={{ width: "auto" }} />
                <span style={{ flex: 1 }}>{t.name}</span><small>₹{t.price}</small>
              </label>
            ))}
            {!shown.length && <p style={{ margin: 8 }}>No toys match.</p>}
          </div>
        </div>

        {chosen.length > 0 && val > 0 && (
          <div>
            <b>Preview</b>
            <table className="adm-table" style={{ marginTop: 6 }}>
              <thead><tr><th>Toy</th><th>Normal price</th><th>Offer price</th></tr></thead>
              <tbody>{chosen.slice(0, 30).map((t) => { const s = sale(f.discountType, val, t.price); const loss = s < (t.costPrice || 0); return <tr key={t.id}><td>{t.name}</td><td>₹{t.price}</td><td style={{ color: loss ? "#c0260c" : undefined, fontWeight: 600 }}>₹{s}{loss ? " (below your cost)" : ""}</td></tr>; })}</tbody>
            </table>
            {chosen.length > 30 && <small>…and {chosen.length - 30} more.</small>}
            {below.length > 0 && <p style={{ color: "#c0260c", fontWeight: 600 }}>{below.length} toy(s) would sell below your cost price, so you would lose money on them.</p>}
          </div>
        )}

        <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} style={{ width: "auto" }} />Switched on</label>
        <div style={{ display: "flex", gap: 10, alignItems: "center", flexWrap: "wrap" }}>
          <button className="primary-btn" type="submit">{editId ? "Save offer" : "Create offer"}</button>
          {editId && <button type="button" className="ghost-btn" onClick={reset}>Cancel</button>}
          {msg && <span style={{ color: "#137a42", fontWeight: 600 }}>{msg}</span>}
        </div>
      </form>

      <div className="adm-table-wrap">
        <table className="adm-table">
          <thead><tr><th>Offer</th><th>Discount</th><th>Toys</th><th>Runs</th><th>Status</th><th></th></tr></thead>
          <tbody>
            {list.map((o) => (
              <tr key={o.id}>
                <td><b>{o.title}</b></td>
                <td>{o.label}</td>
                <td>{String(o.toyIds || "").split(",").filter(Boolean).length}</td>
                <td>{when(o.startsAt)} → {when(o.endsAt)}</td>
                <td><span className={"pill-status " + (tone[o.status] || "neutral")}>{o.status === "LIVE" ? "Live" : o.status === "SCHEDULED" ? "Scheduled" : o.status === "ENDED" ? "Ended" : "Off"}</span></td>
                <td style={{ whiteSpace: "nowrap" }}>
                  <button type="button" onClick={() => edit(o)}>Edit</button>{" "}
                  <button type="button" onClick={() => flip(o)}>{o.active ? "Turn off" : "Turn on"}</button>{" "}
                  <button type="button" onClick={() => del(o)}>Delete</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {!list.length && <p className="adm-empty">No offers yet. Create the first one above.</p>}
      </div>
    </div>
  );
}
