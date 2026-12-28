import React, { useEffect, useState } from "react";
import { inr } from "../services/api.js";
import { downloadXlsx } from "../utils/xlsx.js";

const fmt = (d) => d.toLocaleDateString("en-CA"); // YYYY-MM-DD in the browser's own time zone
const today = () => fmt(new Date());
const shift = (iso, n) => { const d = new Date(iso + "T12:00:00"); d.setDate(d.getDate() + n); return fmt(d); };
const pretty = (iso) => new Date(iso + "T12:00:00").toLocaleDateString("en-IN", { weekday: "long", day: "numeric", month: "long", year: "numeric" });
const good = (n) => (n < 0 ? "#d64c54" : "#21966a");
const CAT = { MARKETING: "Marketing & ads", PACKAGING: "Packaging", SHIPPING: "Courier / shipping", OTHER: "Other" };

function Line({ label, value, sign, bold, color, note }) {
  return (
    <div className="stock-line" style={bold ? { borderTop: "1px solid #e3e8f1", paddingTop: 10 } : null}>
      <span>{sign ? sign + " " : ""}{bold ? <b>{label}</b> : label}{note && <small> {note}</small>}</span>
      <strong style={{ color: color || "#29364b" }}>{inr(value)}</strong>
    </div>
  );
}

/** One order of the day. "Edit costs" lets the owner type the real courier bill, packing and other costs. */
function OrderRow({ o, call, setErr, onSaved }) {
  const [edit, setEdit] = useState(false);
  const [v, setV] = useState({});
  const start = () => { setV({ courier: o.courier, packaging: o.packaging, paymentCharge: o.paymentCharge, otherCost: o.otherCost }); setEdit(true); };
  async function save() {
    try {
      await call("/orders/" + o.id + "/costs", { method: "PUT", body: JSON.stringify({ courier: Number(v.courier || 0), packaging: Number(v.packaging || 0), paymentCharge: Number(v.paymentCharge || 0), otherCost: Number(v.otherCost || 0) }) });
      setEdit(false); onSaved();
    } catch (e) { setErr(e.message); }
  }
  const box = (k) => <input type="number" min="0" style={{ width: 72 }} value={v[k]} onChange={(e) => setV({ ...v, [k]: e.target.value })} />;
  return (
    <tr>
      <td><b>#{o.id}</b><small style={{ display: "block" }}>{o.time} · {o.channel === "STORE" ? "Store" : (o.city || "") + " " + (o.pincode || "")}</small></td>
      <td>{inr(o.sales - o.discount)}</td>
      <td>{inr(o.toyCost)}{o.missingCost > 0 && <small style={{ display: "block", color: "#d64c54" }}>no cost price</small>}</td>
      <td>{inr(o.delivery)}</td>
      <td>{edit ? box("courier") : inr(o.courier)}</td>
      <td>{edit ? box("packaging") : inr(o.packaging)}</td>
      <td>{edit ? box("paymentCharge") : inr(o.paymentCharge)}</td>
      <td>{edit ? box("otherCost") : inr(o.otherCost)}</td>
      <td style={{ color: good(o.profit) }}><b>{inr(o.profit)}</b><small style={{ display: "block", color: "#8792a4" }}>{o.actual ? "actual costs" : "estimated"}</small></td>
      <td>{edit
        ? <span className="row-actions"><button className="text-action" onClick={save}>Save</button><button className="danger-action" onClick={() => setEdit(false)}>Cancel</button></span>
        : <button className="text-action" onClick={start}>Edit costs</button>}</td>
    </tr>
  );
}

/** Admin "Profit" page. Every order carries its own costs; the day and period reports add them up. */
export default function ProfitPage({ call, setErr }) {
  const [day, setDay] = useState(today());
  const [dr, setDr] = useState(null);       // report for the chosen day
  const [dorders, setDorders] = useState(null);
  const [days, setDays] = useState(30);
  const [custom, setCustom] = useState({ from: "", to: "" });
  const [r, setR] = useState(null);         // report for a period
  const [set, setSet] = useState(null);
  const [rules, setRules] = useState([]);
  const [list, setList] = useState([]);
  const [msg, setMsg] = useState("");
  const [costMsg, setCostMsg] = useState("");
  const [ex, setEx] = useState({ group: "month", range: "all", from: "", to: "" });
  const [busy, setBusy] = useState(false);
  const [x, setX] = useState({ date: today(), category: "MARKETING", amount: "", note: "" });

  const q = custom.from && custom.to ? `from=${custom.from}&to=${custom.to}` : `days=${days}`;
  const loadDay = () => {
    call(`/profit?from=${day}&to=${day}`).then(setDr).catch((e) => setErr(e.message));
    call("/profit-orders?date=" + day).then(setDorders).catch((e) => setErr(e.message));
  };
  const loadPeriod = () => call("/profit?" + q).then(setR).catch((e) => setErr(e.message));
  const loadList = () => call("/expenses?" + (custom.from && custom.to ? `from=${custom.from}&to=${custom.to}` : "")).then(setList).catch((e) => setErr(e.message));
  const refresh = () => { loadDay(); loadPeriod(); loadList(); };
  useEffect(() => { setDr(null); setDorders(null); loadDay(); }, [day]); // eslint-disable-line
  useEffect(() => { loadPeriod(); loadList(); }, [q]); // eslint-disable-line
  useEffect(() => {
    call("/profit-settings").then((d) => {
      const { courierRules, ...rest } = d;
      setSet(Object.fromEntries(Object.entries(rest).map(([k, v]) => [k, typeof v === "boolean" ? v : String(v)])));
      setRules((courierRules || []).map((c) => ({ prefix: c.prefix, cost: String(c.cost) })));
    }).catch((e) => setErr(e.message));
  }, []); // eslint-disable-line

  async function saveSettings(e) {
    e.preventDefault(); setMsg(""); setErr("");
    try {
      const body = { deductGst: !!set.deductGst, courierRules: rules.filter((c) => c.prefix).map((c) => ({ prefix: c.prefix, cost: Number(c.cost || 0) })) };
      ["costCourierPerOrder", "costPackagingPerOrder", "gatewayFeePercent", "codFeePerOrder", "marketingMonthly", "otherMonthly"].forEach((k) => { body[k] = Number(set[k] || 0); });
      await call("/profit-settings", { method: "PUT", body: JSON.stringify(body) });
      setMsg("Saved. These costs are used for orders sold from now on. Orders already counted keep their saved costs.");
      refresh();
    } catch (er) { setErr(er.message); }
  }
  async function addExpense(e) {
    e.preventDefault(); setErr("");
    try {
      await call("/expenses", { method: "POST", body: JSON.stringify({ ...x, amount: Number(x.amount) }) });
      setX({ ...x, amount: "", note: "" }); refresh();
    } catch (er) { setErr(er.message); }
  }
  async function removeExpense(id) {
    if (!window.confirm("Delete this expense?")) return;
    try { await call("/expenses/" + id, { method: "DELETE" }); refresh(); } catch (er) { setErr(er.message); }
  }
  const setRule = (i, k, v) => setRules(rules.map((c, j) => (j === i ? { ...c, [k]: k === "prefix" ? v.replace(/\D/g, "").slice(0, 6) : v } : c)));

  async function refreshToyCosts() {
    if (!window.confirm("Recalculate the toy cost of every past order using the cost prices your products have now?")) return;
    try { const d = await call("/profit/refresh-toy-costs", { method: "POST" }); setCostMsg(`Toy cost updated on ${d.updatedOrders} order(s).`); refresh(); } catch (e) { setErr(e.message); }
  }
  async function downloadExcel() {
    setErr("");
    const now = new Date(), y = now.getFullYear();
    let from = "", to = "";
    if (ex.range === "month") { from = fmt(new Date(y, now.getMonth(), 1)); to = today(); }
    else if (ex.range === "last30") { from = shift(today(), -29); to = today(); }
    else if (ex.range === "thisYear") { from = `${y}-01-01`; to = today(); }
    else if (ex.range === "lastYear") { from = `${y - 1}-01-01`; to = `${y - 1}-12-31`; }
    else if (ex.range === "custom") {
      if (!ex.from || !ex.to) { setErr("Choose both dates for the custom period."); return; }
      from = ex.from; to = ex.to;
    }
    setBusy(true);
    try {
      const qs = `group=${ex.group}` + (from ? `&from=${from}` : "") + (to ? `&to=${to}` : "");
      const d = await call("/profit-series?" + qs);
      const exp = await call(`/expenses?from=${d.from}&to=${d.to}`);
      const label = { day: "Day", month: "Month", year: "Year" }[d.group];
      const pct = (a, b) => (b > 0 ? Math.round((a * 1000) / b) / 10 : 0);
      const sum = (k) => d.rows.reduce((t, r) => t + Number(r[k] || 0), 0);
      const mk = (r) => [r.label, r.orders, r.itemsSold, r.sales, r.discount, r.gst, r.netSales, r.toyCost, r.grossProfit, pct(r.grossProfit, r.netSales), r.deliveryCollected, r.courier, r.packaging, r.paymentCharges, r.orderOther, r.refunds, r.toyCostRecovered, r.returnCourier, r.cancelledLoss, r.marketing, r.other, r.netProfit, pct(r.netProfit, r.netSales + r.deliveryCollected), r.orders ? Math.round(r.netProfit / r.orders) : 0];
      const total = { label: "Total", orders: sum("orders"), itemsSold: sum("itemsSold"), sales: sum("sales"), discount: sum("discount"), gst: sum("gst"), netSales: sum("netSales"), toyCost: sum("toyCost"), grossProfit: sum("grossProfit"), deliveryCollected: sum("deliveryCollected"), courier: sum("courier"), packaging: sum("packaging"), paymentCharges: sum("paymentCharges"), orderOther: sum("orderOther"), refunds: sum("refunds"), toyCostRecovered: sum("toyCostRecovered"), returnCourier: sum("returnCourier"), cancelledLoss: sum("cancelledLoss"), marketing: sum("marketing"), other: sum("other"), netProfit: sum("netProfit") };
      const I = (h) => ({ h, t: "int" });
      const profitCols = [{ h: label, w: 13 }, I("Orders"), I("Items sold"), I("Sales (₹)"), I("Discounts (₹)"), I("GST (₹)"), I("Net sales (₹)"), I("Toy cost (₹)"), I("Gross profit (₹)"), { h: "Gross margin %", t: "dec" }, I("Delivery collected (₹)"), I("Courier (₹)"), I("Packaging (₹)"), I("Payment charges (₹)"), I("Other order costs (₹)"), I("Refunds (₹)"), I("Toy cost back in stock (₹)"), I("Return courier (₹)"), I("Lost on cancelled after shipping (₹)"), I("Marketing (₹)"), I("Other costs (₹)"), I("Net profit (₹)"), { h: "Net margin %", t: "dec" }, I("Profit per order (₹)")];
      const orderCols = [{ h: "Date", w: 12 }, { h: "Time", w: 8 }, { h: "Order", w: 12 }, { h: "Customer", w: 22 }, { h: "City", w: 16 }, { h: "Pincode", w: 10 }, { h: "Channel" }, { h: "Payment" }, I("Items"), I("Sold for (₹)"), I("Toy cost (₹)"), I("Delivery paid (₹)"), I("Courier (₹)"), I("Packing (₹)"), I("Payment charge (₹)"), I("Other (₹)"), I("Profit (₹)"), { h: "Costs" }];
      const orderRows = d.orders.map((o) => [o.date, o.time, o.id, o.name, o.city, o.pincode, o.channel === "STORE" ? "Store" : "Online", o.payment, o.items, o.sales - o.discount, o.toyCost, o.delivery, o.courier, o.packaging, o.paymentCharge, o.otherCost, o.profit, o.actual ? "Actual" : "Estimated"]);
      downloadXlsx(`profit-${d.group}wise-${d.from}-to-${d.to}.xlsx`, [
        { name: `Profit ${label}wise`, cols: profitCols, rows: d.rows.map(mk), totals: mk({ ...total, netSales: total.netSales }) },
        { name: "Orders", cols: orderCols, rows: orderRows },
        { name: "Returns & cancellations", cols: [{ h: "Date", w: 12 }, { h: "Order", w: 12 }, { h: "What happened", w: 26 }, { h: "Toys", w: 40 }, { h: "Condition" }, I("Refund (₹)"), I("Toy cost back in stock (₹)"), I("Return courier (₹)"), I("Lost costs (₹)"), I("Effect on profit (₹)")], rows: d.events.map((e) => [e.date, e.order, e.type, e.detail, e.condition ? (e.condition === "RESELLABLE" ? "Sold again" : "Damaged") : "", e.refund, e.toyCostRecovered, e.returnCourier, e.lostCosts, -e.impact]) },
        { name: "Expenses added", cols: [{ h: "Date", w: 12 }, { h: "Type", w: 20 }, I("Amount (₹)"), { h: "Note", w: 40 }], rows: exp.map((e) => [e.date, CAT[e.category] || e.category, e.amount, e.note]) },
      ]);
    } catch (e) { setErr(e.message); } finally { setBusy(false); }
  }

  const orderCosts = dr ? dr.courier + dr.packaging + dr.paymentCharges + dr.orderOther : 0;
  const overheads = dr ? dr.marketing + dr.other : 0;

  return (
    <>
      {/* ───────── 1. ONE DAY, ORDER BY ORDER ───────── */}
      <section className="adm-card">
        <div className="card-heading"><div><h3>Profit for one day</h3><p>{pretty(day)}</p></div>
          <div className="range-tabs">
            <button className={day === today() ? "on" : ""} onClick={() => setDay(today())}>Today</button>
            <button className={day === shift(today(), -1) ? "on" : ""} onClick={() => setDay(shift(today(), -1))}>Yesterday</button>
          </div>
        </div>
        <div className="exp-row" style={{ marginBottom: 14 }}>
          <button className="ghost-btn" onClick={() => setDay(shift(day, -1))}>← Previous day</button>
          <label>Choose a date<input type="date" value={day} max={today()} onChange={(e) => e.target.value && setDay(e.target.value)} /></label>
          <button className="ghost-btn" disabled={day >= today()} onClick={() => setDay(shift(day, 1))}>Next day →</button>
        </div>

        {!dr || !dorders ? <p className="adm-empty">Loading…</p> : (
          <>
            <div className="mini-metrics">
              <div><small>Orders</small><b>{dr.orders}</b></div>
              <div><small>Net sales</small><b>{inr(dr.netSales)}</b></div>
              <div><small>Gross profit</small><b style={{ color: good(dr.grossProfit) }}>{inr(dr.grossProfit)}</b></div>
              <div><small>Net profit</small><b style={{ color: good(dr.netProfit) }}>{inr(dr.netProfit)}</b></div>
            </div>

            <h4 className="sub-title">Orders on this day</h4>
            {dorders.length === 0 ? <p className="adm-empty">No sales on this day.</p> : (
              <div className="adm-table-wrap">
                <table className="adm-table">
                  <thead><tr><th>Order</th><th>Sold for</th><th>Toy cost</th><th>Delivery paid by customer</th><th>Courier</th><th>Packing</th><th>Payment charge</th><th>Other</th><th>Profit</th><th /></tr></thead>
                  <tbody>{dorders.map((o) => <OrderRow key={o.id} o={o} call={call} setErr={setErr} onSaved={refresh} />)}</tbody>
                </table>
              </div>
            )}
            <p className="muted">Profit on an order = sold for − toy cost + delivery paid by the customer − courier − packing − payment charge − other. Courier is estimated from the delivery pincode until you press <b>Edit costs</b> and type the real courier bill.</p>

            {dr.events && dr.events.length > 0 && <>
              <h4 className="sub-title">Returns and cancellations on this day</h4>
              <div className="adm-table-wrap">
                <table className="adm-table">
                  <thead><tr><th>Order</th><th>What happened</th><th>Refund</th><th>Toy cost back</th><th>Courier / lost</th><th>Effect on profit</th></tr></thead>
                  <tbody>{dr.events.map((e, i) => (
                    <tr key={i}>
                      <td><b>#{e.order}</b></td>
                      <td>{e.type}<small>{e.detail}{e.condition ? ` · ${e.condition === "RESELLABLE" ? "sold again" : "damaged"}` : ""}</small></td>
                      <td>{inr(e.refund)}</td><td>{inr(e.toyCostRecovered)}</td><td>{inr(e.returnCourier + e.lostCosts)}</td>
                      <td style={{ color: good(-e.impact) }}><b>− {inr(e.impact)}</b></td>
                    </tr>))}</tbody>
                </table>
              </div>
            </>}

            <h4 className="sub-title">The day in total</h4>
            <Line label="Toy sales (items, selling price)" value={dr.sales} />
            <Line sign="−" label="Discounts given" value={dr.discount} />
            {dr.deductGst && <Line sign="−" label="GST included in prices" value={dr.gst} />}
            <Line sign="−" label="Cost of toys sold" value={dr.toyCost} />
            <Line label="Gross profit" value={dr.grossProfit} bold color={good(dr.grossProfit)} />
            <Line sign="+" label="Delivery charges collected" value={dr.deliveryCollected} />
            <Line sign="−" label="Costs on the orders (courier, packing, payment, other)" value={orderCosts} />
            {(dr.refunds > 0 || dr.returnCourier > 0 || dr.cancelledLoss > 0 || dr.toyCostRecovered > 0) && <>
              <Line sign="−" label="Refunds given on returns" value={dr.refunds} />
              <Line sign="+" label="Toy cost back in stock (toys that can be sold again)" value={dr.toyCostRecovered} />
              <Line sign="−" label="Return courier cost" value={dr.returnCourier} />
              <Line sign="−" label="Lost on orders cancelled after shipping" value={dr.cancelledLoss} note="courier, packing and payment charges already spent" />
            </>}
            <Line sign="−" label="Day costs not tied to an order (marketing, rent, other)" value={overheads} note="monthly amount ÷ 30 plus expenses added for this date" />
            <Line label="Net profit for the day" value={dr.netProfit} bold color={good(dr.netProfit)} />
          </>
        )}
      </section>

      {/* ───────── 2. A PERIOD ───────── */}
      <section className="adm-card">
        <div className="card-heading">
          <div><h3>Profit report for a period</h3><p>Added up from every order and expense{r ? ` · ${r.from} to ${r.to}` : ""}</p></div>
          <div className="range-tabs">
            {[[7, "7 days"], [30, "30 days"], [90, "90 days"]].map(([d, l]) => (
              <button key={d} className={!custom.from && days === d ? "on" : ""} onClick={() => { setCustom({ from: "", to: "" }); setDays(d); }}>{l}</button>
            ))}
          </div>
        </div>
        <div className="exp-row" style={{ marginBottom: 14 }}>
          <label>From<input type="date" value={custom.from} max={today()} onChange={(e) => setCustom({ ...custom, from: e.target.value })} /></label>
          <label>To<input type="date" value={custom.to} max={today()} onChange={(e) => setCustom({ ...custom, to: e.target.value })} /></label>
          {custom.from && <button className="ghost-btn" onClick={() => setCustom({ from: "", to: "" })}>Clear dates</button>}
        </div>
        {!r ? <p className="adm-empty">Loading…</p> : (
          <>
            <div className="mini-metrics">
              <div><small>Net sales</small><b>{inr(r.netSales)}</b></div>
              <div><small>Gross profit</small><b style={{ color: good(r.grossProfit) }}>{inr(r.grossProfit)}</b></div>
              <div><small>Net profit</small><b style={{ color: good(r.netProfit) }}>{inr(r.netProfit)}</b></div>
              <div><small>Profit per order</small><b>{inr(r.profitPerOrder)}</b></div>
            </div>
            <Line label="Toy sales (items, selling price)" value={r.sales} />
            <Line sign="−" label="Discounts given" value={r.discount} />
            {r.deductGst && <Line sign="−" label="GST included in prices" value={r.gst} />}
            <Line sign="−" label="Cost of toys sold" value={r.toyCost} />
            <Line label={`Gross profit (${r.grossMargin}% margin)`} value={r.grossProfit} bold color={good(r.grossProfit)} />
            <Line sign="+" label="Delivery charges collected" value={r.deliveryCollected} />
            <Line sign="−" label="Courier / shipping" value={r.courier} note={`(${r.shippedOrders} shipped order${r.shippedOrders === 1 ? "" : "s"})`} />
            <Line sign="−" label="Packaging" value={r.packaging} />
            <Line sign="−" label="Payment gateway & COD charges" value={r.paymentCharges} />
            <Line sign="−" label="Other order costs" value={r.orderOther} />
            <Line sign="−" label="Refunds given on returns" value={r.refunds} />
            <Line sign="+" label="Toy cost back in stock (resellable returns)" value={r.toyCostRecovered} />
            <Line sign="−" label="Return courier cost" value={r.returnCourier} />
            <Line sign="−" label="Lost on orders cancelled after shipping" value={r.cancelledLoss} />
            <Line sign="−" label="Marketing & ads" value={r.marketing} />
            <Line sign="−" label="Other costs (rent, salary, tools)" value={r.other} />
            <Line label={`Net profit (${r.netMargin}% of sales)`} value={r.netProfit} bold color={good(r.netProfit)} />
            {r.linesWithoutCost > 0 && <p className="adm-alert" style={{ margin: "10px 0 0" }}>{r.linesWithoutCost} sold item(s) have no cost price, so profit looks too high. Add the cost price when you edit each product. It is picked up here by itself.</p>}
            <p className="muted">Toy cost comes from each product's cost price. Changed a cost price that was already set? <button className="text-action" onClick={refreshToyCosts}>Recalculate toy cost for all orders</button></p>
            {costMsg && <p className="muted" style={{ color: "#21966a" }}>{costMsg}</p>}
          </>
        )}
      </section>

      {/* ───────── 2b. EXCEL DOWNLOAD ───────── */}
      <section className="adm-card">
        <div className="card-heading"><div><h3>Download Excel</h3><p>Profit report for any period, grouped by day, month or year</p></div></div>
        <div className="exp-row">
          <label>Group by
            <select value={ex.group} onChange={(e) => setEx({ ...ex, group: e.target.value })}>
              <option value="day">Day wise</option><option value="month">Month wise</option><option value="year">Year wise</option>
            </select></label>
          <label>Period
            <select value={ex.range} onChange={(e) => setEx({ ...ex, range: e.target.value })}>
              <option value="month">This month</option><option value="last30">Last 30 days</option><option value="thisYear">This year</option>
              <option value="lastYear">Last year</option><option value="all">All time (all years)</option><option value="custom">Choose dates…</option>
            </select></label>
          {ex.range === "custom" && <>
            <label>From<input type="date" value={ex.from} max={today()} onChange={(e) => setEx({ ...ex, from: e.target.value })} /></label>
            <label>To<input type="date" value={ex.to} max={today()} onChange={(e) => setEx({ ...ex, to: e.target.value })} /></label>
          </>}
          <button className="primary-btn" disabled={busy} onClick={downloadExcel}>{busy ? "Preparing…" : "Download Excel"}</button>
        </div>
        <p className="muted">The file has four sheets: profit by {ex.group}, every order with its costs, returns and cancellations, and the expenses you added. Pick "Year wise" with "All time" to compare year against year.</p>
      </section>

      <div className="overview-grid">
        {/* ───────── 3. DEFAULT COSTS ───────── */}
        <section className="adm-card">
          <div className="card-heading"><div><h3>Default costs for each order</h3><p>Each new order gets these as an estimate. Fix any order with the real bill in the day view.</p></div></div>
          {!set ? <p className="adm-empty">Loading…</p> : (
            <form onSubmit={saveSettings}>
              <h4 className="sub-title" style={{ marginTop: 0 }}>Courier cost by delivery pincode</h4>
              <p className="muted">Courier rates are different for every part of India. Enter the start of the pincode and what the courier charges you. The longest match wins.</p>
              {rules.map((c, i) => (
                <div className="exp-row" key={i} style={{ marginBottom: 8 }}>
                  <label>Pincode starts with<input value={c.prefix} onChange={(e) => setRule(i, "prefix", e.target.value)} placeholder="e.g. 411 or 40 or 1" /></label>
                  <label>Courier cost ₹<input type="number" min="0" value={c.cost} onChange={(e) => setRule(i, "cost", e.target.value)} /></label>
                  <button type="button" className="danger-action" onClick={() => setRules(rules.filter((_, j) => j !== i))}>Remove</button>
                </div>
              ))}
              <button type="button" className="ghost-btn" onClick={() => setRules([...rules, { prefix: "", cost: "" }])}>+ Add pincode rate</button>
              <div className="form-grid" style={{ marginTop: 12 }}>
                <label>Courier cost for any other pincode (₹)
                  <input type="number" min="0" value={set.costCourierPerOrder} onChange={(e) => setSet({ ...set, costCourierPerOrder: e.target.value })} />
                  <small>Used when no rate above matches.</small></label>
              </div>
              <p className="muted">Example: 411 = ₹40 (Pune), 40 = ₹70 (rest of Maharashtra), 1 = ₹95 (Delhi region), other = ₹110.</p>

              <h4 className="sub-title">Same for every order</h4>
              <div className="form-grid">
                <label>Packaging cost per order (₹)<input type="number" min="0" value={set.costPackagingPerOrder} onChange={(e) => setSet({ ...set, costPackagingPerOrder: e.target.value })} /><small>Box, tape, filler, label.</small></label>
                <label>Online payment charge (%)<input type="number" min="0" step="0.1" value={set.gatewayFeePercent} onChange={(e) => setSet({ ...set, gatewayFeePercent: e.target.value })} /><small>Taken from online payments.</small></label>
                <label>Cash on delivery charge per order (₹)<input type="number" min="0" value={set.codFeePerOrder} onChange={(e) => setSet({ ...set, codFeePerOrder: e.target.value })} /><small>Courier fee for collecting cash.</small></label>
              </div>

              <h4 className="sub-title">Monthly costs, shared over the days</h4>
              <div className="form-grid">
                <label>Marketing & ads per month (₹)<input type="number" min="0" value={set.marketingMonthly} onChange={(e) => setSet({ ...set, marketingMonthly: e.target.value })} /></label>
                <label>Other monthly costs (₹)<input type="number" min="0" value={set.otherMonthly} onChange={(e) => setSet({ ...set, otherMonthly: e.target.value })} /><small>Rent, salary, internet, software.</small></label>
                <label className="check-label wide"><input type="checkbox" checked={!!set.deductGst} onChange={(e) => setSet({ ...set, deductGst: e.target.checked })} /> My selling prices include GST that I pay to the government</label>
              </div>
              <p className="muted">Courier, packaging and COD costs are counted only for online orders. Store (POS) sales have no shipping.</p>
              {msg && <p className="muted" style={{ color: "#21966a" }}>{msg}</p>}
              <button className="primary-btn">Save cost settings</button>
            </form>
          )}
        </section>

        {/* ───────── 4. REAL EXPENSES ───────── */}
        <section className="adm-card">
          <div className="card-heading"><div><h3>Add an expense</h3><p>Real spending that is not on one order, such as an ads top-up.</p></div></div>
          <form onSubmit={addExpense}>
            <div className="exp-row">
              <label>Date<input type="date" value={x.date} max={today()} onChange={(e) => setX({ ...x, date: e.target.value })} required /></label>
              <label>Type<select value={x.category} onChange={(e) => setX({ ...x, category: e.target.value })}>{Object.entries(CAT).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
              <label>Amount ₹<input type="number" min="1" value={x.amount} onChange={(e) => setX({ ...x, amount: e.target.value })} required /></label>
            </div>
            <div className="exp-row" style={{ marginTop: 10 }}>
              <label>Note (optional)<input value={x.note} maxLength={200} onChange={(e) => setX({ ...x, note: e.target.value })} placeholder="e.g. Instagram ads, Diwali campaign" /></label>
              <button className="primary-btn">Add expense</button>
            </div>
          </form>
          <p className="muted">It is counted on its date, on top of the monthly amounts. Use either the monthly amount or this list for the same cost, not both.</p>
          <h4 className="sub-title">Expenses in the period above</h4>
          {list.length === 0 && <p className="adm-empty">No expenses added.</p>}
          {list.map((e) => (
            <div className="stock-line" key={e.id}>
              <span>{e.date} · {CAT[e.category] || e.category}{e.note ? ` · ${e.note}` : ""}</span>
              <strong style={{ color: "#29364b" }}>{inr(e.amount)} <button className="danger-action" onClick={() => removeExpense(e.id)}>Delete</button></strong>
            </div>
          ))}
        </section>
      </div>
    </>
  );
}
