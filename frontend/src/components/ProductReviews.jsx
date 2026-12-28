import { useEffect, useRef, useState } from "react";
import { useLocation } from "react-router-dom";
import { api, tok } from "../services/api.js";
import { useStore } from "../context/store.jsx";
import Stars from "./Stars.jsx";

const MAX_FILES = 4, MAX_IMG = 5 * 1024 * 1024, MAX_VID = 30 * 1024 * 1024;
const isVideoFile = (f) => f.type.startsWith("video/");

/** Customer reviews of one toy: average stars, comments with photos and videos, and a form to add your own. */
export default function ProductReviews({ toyId }) {
  const { user, setLoginOpen } = useStore();
  const [data, setData] = useState(null);
  const [rating, setRating] = useState(0);
  const [hover, setHover] = useState(0);
  const [comment, setComment] = useState("");
  const [files, setFiles] = useState([]);          // { file, preview, video }
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState({ ok: false, text: "" });
  const [big, setBig] = useState(null);            // photo shown large
  const [open, setOpen] = useState(false);
  const [elig, setElig] = useState({ canReview: false, reason: "LOGIN" });
  const input = useRef(null);
  const { search, hash } = useLocation();
  const wantsForm = new URLSearchParams(search).get("review") === "1";

  const load = () => api(`/api/toys/${toyId}/reviews`).then(setData).catch(() => setData({ count: 0, average: 0, histogram: [0, 0, 0, 0, 0], reviews: [] }));
  useEffect(() => { // may this customer review? only after the toy was delivered to them, once
    if (!user) { setElig({ canReview: false, reason: "LOGIN" }); return; }
    api(`/api/toys/${toyId}/reviews/eligibility`).then(setElig).catch(() => setElig({ canReview: false, reason: "NOT_BOUGHT" }));
  }, [toyId, user && user.id, data && data.count]); // eslint-disable-line
  useEffect(() => { load(); setOpen(false); setMsg({ ok: false, text: "" }); }, [toyId]); // eslint-disable-line
  useEffect(() => () => files.forEach((f) => URL.revokeObjectURL(f.preview)), []); // eslint-disable-line

  // coming from "My Orders" (?review=1) or a #reviews link: scroll to the reviews and open the form for a logged-in customer
  useEffect(() => {
    if (!data || (!wantsForm && hash !== "#reviews")) return;
    if (wantsForm && user && elig.canReview) setOpen(true);
    const t = setTimeout(() => { const el = document.getElementById("reviews"); if (el) el.scrollIntoView({ behavior: "smooth", block: "start" }); }, 150);
    return () => clearTimeout(t);
  }, [!!data, wantsForm, hash, user && user.id, elig.canReview]); // eslint-disable-line

  const pick = (e) => {
    const list = Array.from(e.target.files || []);
    e.target.value = "";
    const next = [...files];
    for (const f of list) {
      if (next.length >= MAX_FILES) { setMsg({ ok: false, text: `You can add up to ${MAX_FILES} photos or videos.` }); break; }
      const video = isVideoFile(f);
      if (!video && !f.type.startsWith("image/")) { setMsg({ ok: false, text: "Please choose photos or videos only." }); continue; }
      if (!video && f.size > MAX_IMG) { setMsg({ ok: false, text: "Photos must be under 5 MB." }); continue; }
      if (video && f.size > MAX_VID) { setMsg({ ok: false, text: "Videos must be under 30 MB." }); continue; }
      next.push({ file: f, preview: URL.createObjectURL(f), video });
    }
    setFiles(next);
  };
  const drop = (i) => { URL.revokeObjectURL(files[i].preview); setFiles(files.filter((_, k) => k !== i)); };

  const uploadOne = async (f) => {
    const fd = new FormData(); fd.append("file", f);
    const r = await fetch("/api/reviews/upload", { method: "POST", headers: { Authorization: "Bearer " + tok() }, body: fd });
    let d = null; try { d = await r.json(); } catch { /* empty */ }
    if (!r.ok) throw new Error((d && d.message) || "Upload failed. Please try again.");
    return d.url;
  };

  const submit = async (e) => {
    e.preventDefault();
    setMsg({ ok: false, text: "" });
    if (!rating) { setMsg({ ok: false, text: "Please tap the stars to rate this toy." }); return; }
    if (comment.trim().length < 3) { setMsg({ ok: false, text: "Please write a short comment." }); return; }
    setBusy(true);
    try {
      const urls = [];
      for (const f of files) urls.push(await uploadOne(f.file));
      const d = await api(`/api/toys/${toyId}/reviews`, { method: "POST", body: { rating, comment: comment.trim(), media: urls } });
      files.forEach((f) => URL.revokeObjectURL(f.preview));
      setFiles([]); setComment(""); setRating(0); setOpen(false);
      setMsg({ ok: true, text: d.message || "Thank you! Your review is now showing." });
      load();
    } catch (x) { setMsg({ ok: false, text: x.message }); } finally { setBusy(false); }
  };

  if (!data) return null;
  const total = data.count, hist = data.histogram || [0, 0, 0, 0, 0];

  return (
    <section id="reviews" className="rvw">
      <h2>Customer reviews</h2>
      <div className="rvw-top">
        <div className="rvw-sum">
          <div className="rvw-avg">{total ? data.average.toFixed(1) : "–"}</div>
          <Stars value={data.average} size={22} />
          <small>{total ? `${total} review${total === 1 ? "" : "s"}` : "No reviews yet"}</small>
        </div>
        <div className="rvw-bars">
          {[5, 4, 3, 2, 1].map((n) => (
            <div key={n} className="rvw-bar"><span>{n}★</span><i><u style={{ width: (total ? (hist[n - 1] / total) * 100 : 0) + "%" }} /></i><em>{hist[n - 1]}</em></div>
          ))}
        </div>
        <div className="rvw-cta">
          {!user ? (
            <button className="btn" onClick={() => setLoginOpen(true)}>Log in to review</button>
          ) : elig.canReview ? (
            <button className="btn" onClick={() => setOpen((v) => !v)}>{open ? "Close" : "Write a review"}</button>
          ) : (
            <small className="rvw-lock">{elig.reason === "DONE" ? "✔ You have already reviewed this toy." : "🔒 Only customers who bought and received this toy can review it."}</small>
          )}
          {elig.canReview && <small>Share a photo or video of the toy</small>}
        </div>
      </div>

      {msg.text && !open && <p className={"hint " + (msg.ok ? "ok" : "bad")}>{msg.text}</p>}

      {open && user && elig.canReview && (
        <form className="rvw-form" onSubmit={submit}>
          <b>Your rating</b>
          <div className="rvw-pick" onMouseLeave={() => setHover(0)}>
            {[1, 2, 3, 4, 5].map((n) => (
              <button type="button" key={n} className={n <= (hover || rating) ? "on" : ""} onMouseEnter={() => setHover(n)} onClick={() => setRating(n)} aria-label={`${n} star${n > 1 ? "s" : ""}`}>★</button>
            ))}
          </div>
          <label>Your comment
            <textarea value={comment} onChange={(e) => setComment(e.target.value)} maxLength={1500} rows={4} placeholder="What did your child like? Is it good quality?" />
          </label>
          <div>
            <b>Photos or videos (optional)</b>
            <div className="rvw-files">
              {files.map((f, i) => (
                <div className="rvw-thumb" key={i}>
                  {f.video ? <video src={f.preview} muted playsInline /> : <img src={f.preview} alt="" />}
                  {f.video && <span className="play">▶</span>}
                  <button type="button" onClick={() => drop(i)} aria-label="Remove">✕</button>
                </div>
              ))}
              {files.length < MAX_FILES && <button type="button" className="rvw-add" onClick={() => input.current && input.current.click()}>＋<small>Add</small></button>}
            </div>
            <input ref={input} type="file" accept="image/*,video/*" multiple hidden onChange={pick} />
            <small className="muted">Up to {MAX_FILES} files. Photos under 5 MB, videos under 30 MB.</small>
          </div>
          {msg.text && <p className={"hint " + (msg.ok ? "ok" : "bad")}>{msg.text}</p>}
          <button className="btn" disabled={busy}>{busy ? "Sending…" : "Submit review"}</button>
        </form>
      )}

      <div className="rvw-list">
        {data.reviews.map((r) => (
          <article className="rvw-item" key={r.id}>
            <div className="rvw-meta">
              <b>{r.name}</b>{r.verified && <span className="rvw-ver">✔ Verified buyer</span>}
              <Stars value={r.rating} size={15} />
              <small>{new Date(r.createdAt).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" })}</small>
            </div>
            <p>{r.comment}</p>
            {r.media.length > 0 && (
              <div className="rvw-media">
                {r.media.map((m) => m.type === "video"
                  ? <video key={m.url} src={m.url} controls preload="metadata" playsInline />
                  : <img key={m.url} src={m.url} alt="Customer photo" loading="lazy" onClick={() => setBig(m.url)} />)}
              </div>
            )}
          </article>
        ))}
        {total === 0 && <p className="muted">Be the first to review this toy.</p>}
      </div>

      {big && <div className="rvw-lightbox" onClick={() => setBig(null)}><img src={big} alt="Customer photo" /><button aria-label="Close">✕</button></div>}
    </section>
  );
}
