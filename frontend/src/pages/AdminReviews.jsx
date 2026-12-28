import React, { useEffect, useState } from "react";
import Stars from "../components/Stars.jsx";

const LABEL = { PENDING: "Waiting", APPROVED: "Showing in shop", HIDDEN: "Hidden" };

/** Admin > Reviews: customer reviews show straight away; hide or delete them here. */
export default function AdminReviews({ call, setErr }) {
  const [list, setList] = useState([]);
  const [filter, setFilter] = useState("ALL");
  const [busy, setBusy] = useState(0);
  const load = () => call("/reviews").then(setList).catch((e) => setErr(e.message));
  useEffect(() => { load(); }, []); // eslint-disable-line

  const setStatus = async (r, status) => { setBusy(r.id); try { await call("/reviews/" + r.id + "/status", { method: "PUT", body: JSON.stringify({ status }) }); await load(); } catch (e) { setErr(e.message); } finally { setBusy(0); } };
  const del = async (r) => { if (!window.confirm("Delete this review and its photos/videos for good?")) return; setBusy(r.id); try { await call("/reviews/" + r.id, { method: "DELETE" }); await load(); } catch (e) { setErr(e.message); } finally { setBusy(0); } };

  const count = (s) => list.filter((r) => r.status === s).length;
  const shown = list.filter((r) => filter === "ALL" || r.status === filter);

  return (
    <div style={{ display: "grid", gap: 14, maxWidth: 940 }}>
      <div className="range-tabs">
        {["ALL", "APPROVED", "HIDDEN"].map((s) => (
          <button key={s} className={filter === s ? "on" : ""} onClick={() => setFilter(s)}>{s === "ALL" ? `All (${list.length})` : `${LABEL[s]} (${count(s)})`}</button>
        ))}
      </div>
      {shown.length === 0 && <p className="adm-empty">Nothing here.</p>}
      {shown.map((r) => (
        <section className="adm-card rvw-adm" key={r.id}>
          <div className="rvw-adm-head">
            <div><b>{r.toyName}</b><br /><small>{r.userName}{r.verified ? " · ✔ bought this toy" : " · has not bought this toy"} · {new Date(r.createdAt).toLocaleString("en-IN", { day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit" })}</small></div>
            <Stars value={r.rating} size={17} />
            <span className={"pill-status " + (r.status === "APPROVED" ? "good" : r.status === "PENDING" ? "neutral" : "bad")}>{LABEL[r.status]}</span>
          </div>
          <p className="rvw-adm-text">{r.comment}</p>
          {r.media.length > 0 && (
            <div className="rvw-media">
              {r.media.map((m) => m.type === "video"
                ? <video key={m.url} src={m.url} controls preload="metadata" playsInline />
                : <a key={m.url} href={m.url} target="_blank" rel="noreferrer"><img src={m.url} alt="Customer photo" loading="lazy" /></a>)}
            </div>
          )}
          <div className="rvw-adm-actions">
            {r.status !== "APPROVED" && <button className="primary-btn" disabled={busy === r.id} onClick={() => setStatus(r, "APPROVED")}>Show again</button>}
            {r.status !== "HIDDEN" && <button type="button" disabled={busy === r.id} onClick={() => setStatus(r, "HIDDEN")}>Hide</button>}
            <button type="button" disabled={busy === r.id} onClick={() => del(r)}>Delete</button>
          </div>
        </section>
      ))}
    </div>
  );
}
