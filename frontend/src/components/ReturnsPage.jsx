import React, { useEffect, useState } from "react";
import { inr } from "../services/api.js";

const LABEL = { REQUESTED: "Requested", APPROVED: "Approved", REJECTED: "Rejected", COMPLETED: "Completed", WITHDRAWN: "Withdrawn" };
const day = (d) => (d ? new Date(d).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" }) : "—");

/** Admin "Returns" tab: approve or reject a request, then complete it when the toys are back. */
export default function ReturnsPage({ call, setErr, onChanged }) {
  const [list, setList] = useState(null);
  const [filter, setFilter] = useState("OPEN");
  const [act, setAct] = useState(null); // { id, mode: "approve" | "reject" | "complete" }
  const [f, setF] = useState({});

  const load = () => call("/returns").then(setList).catch((e) => setErr(e.message));
  useEffect(() => { load(); }, []); // eslint-disable-line

  const shown = (list || []).filter((r) => filter === "ALL" || (filter === "OPEN" ? ["REQUESTED", "APPROVED"].includes(r.status) : r.status === filter));
  const open = (r, mode) => {
    setAct({ id: r.id, mode });
    setF(mode === "complete" ? { itemCondition: "RESELLABLE", refundAmount: String(r.suggestedRefund), returnCourier: "0", adminNote: "" } : { adminNote: "" });
  };

  async function submit(r) {
    setErr("");
    try {
      if (act.mode === "complete") {
        await call(`/returns/${r.id}/complete`, { method: "PUT", body: JSON.stringify({ itemCondition: f.itemCondition, refundAmount: Number(f.refundAmount), returnCourier: Number(f.returnCourier || 0), adminNote: f.adminNote }) });
      } else {
        await call(`/returns/${r.id}/decision`, { method: "PUT", body: JSON.stringify({ approve: act.mode === "approve", adminNote: f.adminNote }) });
      }
      setAct(null); load(); onChanged && onChanged();
    } catch (e) { setErr(e.message); }
  }

  return (
    <section className="adm-card">
      <div className="card-heading">
        <div><h3>Returns</h3><p>Customers ask from My Orders within 7 days of delivery. Approve, then complete when the toys are back.</p></div>
        <select className="status-select" value={filter} onChange={(e) => setFilter(e.target.value)}>
          <option value="OPEN">Needs action</option><option value="ALL">All returns</option>
          {Object.entries(LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
      </div>
      {!list ? <p className="adm-empty">Loading…</p> : shown.length === 0 ? <p className="adm-empty">No returns here.</p> : (
        <div className="adm-table-wrap">
          <table className="adm-table">
            <thead><tr><th>Return</th><th>Customer</th><th>Toys</th><th>Reason</th><th>Refund</th><th>Status</th><th /></tr></thead>
            <tbody>
              {shown.map((r) => (
                <React.Fragment key={r.id}>
                  <tr>
                    <td><b>#{r.id}</b><small>Order {r.orderId} · {day(r.createdAt)}</small></td>
                    <td><b>{r.customer}</b><small>{r.phone}</small></td>
                    <td>{r.items.map((i) => `${i.name} × ${i.qty}`).join(", ")}</td>
                    <td>{r.reasonLabel}{r.note && <small>“{r.note}”</small>}</td>
                    <td>{r.status === "COMPLETED" ? <><b>{inr(r.refundAmount)}</b><small>{r.itemCondition === "RESELLABLE" ? "back in stock" : "damaged"}{r.returnCourier ? ` · courier ${inr(r.returnCourier)}` : ""}</small></> : <small>suggested {inr(r.suggestedRefund)}</small>}</td>
                    <td><span className={"pill-status " + (r.status === "COMPLETED" ? "good" : r.status === "REJECTED" ? "bad" : r.status === "REQUESTED" ? "pending" : "neutral")}>{LABEL[r.status] || r.status}</span></td>
                    <td>
                      {r.status === "REQUESTED" && <span className="row-actions"><button className="text-action" onClick={() => open(r, "approve")}>Approve</button><button className="danger-action" onClick={() => open(r, "reject")}>Reject</button></span>}
                      {r.status === "APPROVED" && <button className="text-action" onClick={() => open(r, "complete")}>Toys received · Complete</button>}
                    </td>
                  </tr>
                  {act && act.id === r.id && (
                    <tr><td colSpan={7} style={{ background: "#f8fafc" }}>
                      {act.mode === "complete" ? (
                        <div className="exp-row">
                          <label>Condition of the toys
                            <select value={f.itemCondition} onChange={(e) => setF({ ...f, itemCondition: e.target.value })}>
                              <option value="RESELLABLE">Can be sold again (add back to stock)</option>
                              <option value="DAMAGED">Damaged (do not add to stock)</option>
                            </select></label>
                          <label>Refund to customer (₹)<input type="number" min="0" value={f.refundAmount} onChange={(e) => setF({ ...f, refundAmount: e.target.value })} /></label>
                          <label>Return courier cost (₹)<input type="number" min="0" value={f.returnCourier} onChange={(e) => setF({ ...f, returnCourier: e.target.value })} /></label>
                          <label>Message to customer (optional)<input value={f.adminNote} maxLength={300} onChange={(e) => setF({ ...f, adminNote: e.target.value })} /></label>
                          <button className="primary-btn" onClick={() => submit(r)}>Complete return</button>
                          <button className="ghost-btn" onClick={() => setAct(null)}>Cancel</button>
                        </div>
                      ) : (
                        <div className="exp-row">
                          <label>{act.mode === "reject" ? "Reason for rejecting (the customer sees this)" : "Message to customer, such as pickup details (optional)"}
                            <input value={f.adminNote} maxLength={300} onChange={(e) => setF({ ...f, adminNote: e.target.value })} /></label>
                          <button className="primary-btn" onClick={() => submit(r)}>{act.mode === "reject" ? "Reject return" : "Approve return"}</button>
                          <button className="ghost-btn" onClick={() => setAct(null)}>Cancel</button>
                        </div>
                      )}
                      {act.mode === "complete" && <p className="muted">The refund is only recorded here. Send the money back through your payment gateway or by cash or UPI yourself. This counts in profit on today's date: the refund is taken off, and the toy cost is added back only if the toys can be sold again.</p>}
                    </td></tr>
                  )}
                </React.Fragment>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
