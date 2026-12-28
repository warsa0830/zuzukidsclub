import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";
import { fixLink, AGES, ageKey, matchesAgeGroup, maxOff } from "../utils/util.jsx";

const px = (i, w = 1400) => `https://images.pexels.com/photos/${i}/pexels-photo-${i}.jpeg?auto=compress&cs=tinysrgb&w=${w}`;
const DEFAULT_BANNERS = [["01-all-toys", "All toys", "/shop"], ["02-under-1000", "Toys under ₹1,000", "/shop?price=0-999"]]
  .map(([f, title, linkUrl]) => ({ title, linkUrl, mediaUrl: `/banners/${f}.jpg`, mobileUrl: `/banners/${f}-phone.jpg` }));
const calm = () => window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
const mHref = (c) => "/shop?cat=" + encodeURIComponent(c);

/** Banner slider. Pictures and links come from Admin > Content > Banners; the whole picture is clickable. */
function Banners() {
  const [admin, setAdmin] = useState(null);
  const [i, setI] = useState(0);
  const [paused, setPaused] = useState(false);
  useEffect(() => { api("/api/banners").then(setAdmin).catch(() => setAdmin([])); }, []);
  const list = admin === null ? [] : admin.length ? admin : DEFAULT_BANNERS;
  const n = list.length;
  useEffect(() => {
    if (n < 2 || paused || calm()) return;
    const t = setInterval(() => setI((x) => (x + 1) % n), 7000);
    return () => clearInterval(t);
  }, [n, paused, i]);
  if (!n) return <div className="wban wempty" />;
  const go = (k) => setI((k + n) % n);
  return (
    <div className="wban" id="hero" onMouseEnter={() => setPaused(true)} onMouseLeave={() => setPaused(false)}>
      <div className="wtrack" style={{ transform: `translateX(-${(i % n) * 100}%)` }}>
        {list.map((b, k) => {
          const link = fixLink(b.linkUrl) || "/shop";
          const props = { className: "wimg", tabIndex: k === i ? undefined : -1, "aria-label": b.title };
          const media = b.mediaType === "VIDEO"
            ? <video src={b.mediaUrl} muted autoPlay loop playsInline />
            : <><img className="wbg" src={b.mediaUrl} alt="" aria-hidden="true" referrerPolicy="no-referrer" /><picture>{b.mobileUrl && <source media="(max-width: 700px)" srcSet={b.mobileUrl} />}<img src={b.mediaUrl} alt={b.title} referrerPolicy="no-referrer" /></picture></>;
          return link.startsWith("/") ? <Link key={k} to={link} {...props}>{media}</Link> : <a key={k} href={link} {...props}>{media}</a>;
        })}
      </div>
      {n > 1 && (
        <>
          <button className="warrow prev" aria-label="Previous banner" onClick={() => go(i - 1)}>‹</button>
          <button className="warrow next" aria-label="Next banner" onClick={() => go(i + 1)}>›</button>
          <div className="wdots">{list.map((_, k) => <button key={k} aria-current={k === i} aria-label={`Show banner ${k + 1}`} onClick={() => go(k)} />)}</div>
        </>
      )}
    </div>
  );
}

/** Picture tile: no buy buttons, a click opens the toy. */
function Tile({ t }) {
  const { money } = useStore();
  return (
    <Link className="tile" to={`/toy/${t.id}`}>
      <span><em aria-hidden="true">{t.emoji || "🧸"}</em>{t.image && <img src={t.image} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</span>
      <b>{t.name} ›</b>
      <small>{money(t.price)}</small>
    </Link>
  );
}


/** For each category that has toys: a clickable strip, then one tile per type. A tile opens the full list with filters. */
function CategoryRows({ toys, tree }) {
  return tree.map((c) => {
    const L = toys.filter((t) => t.category === c.name);
    if (!L.length) return null;
    const pics = [c.image, ...L.map((t) => t.image)].filter(Boolean).slice(0, 2); // admin category photo first
    const types = (c.children || []).map((s) => ({ name: s.name, L: L.filter((t) => t.subCategory === s.name) })).filter((x) => x.L.length);
    return (
      <section key={c.id} className="crow">
        <Link to={mHref(c.name)} className="cstrip" aria-label={`Shop ${c.name}`}>
          <div><h2>{c.name}</h2><p>{L.length} {L.length === 1 ? "toy" : "toys"}, from ₹{Math.min(...L.map((t) => t.price)).toLocaleString("en-IN")}</p><span>Shop now ›</span></div>
          {pics.map((src) => <img key={src} src={src} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />)}
        </Link>
        <div className="ttiles">
          {!types.length && L.slice(0, 6).map((t) => <Tile key={t.id} t={t} />)}
          {types.map((x) => {
            const pic = x.L.find((t) => t.image);
            return (
              <Link key={x.name} className="tile" to={`${mHref(c.name)}&sub=${encodeURIComponent(x.name)}`}>
                <span><em aria-hidden="true">{x.L[0].emoji || "🧸"}</em>{pic && <img src={pic.image} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</span>
                <b>{x.name} ›</b>
              </Link>
            );
          })}
        </div>
      </section>
    );
  });
}

function Reels() {
  const [reels, setReels] = useState([]);
  const [open, setOpen] = useState(null);
  const { toys, money } = useStore();
  const row = useRef(null);
  useEffect(() => { api("/api/reels").then(setReels).catch(() => {}); }, []);
  useEffect(() => {
    if (!row.current || !("IntersectionObserver" in window)) return;
    const vo = new IntersectionObserver((es) => es.forEach((e) => { e.isIntersecting ? e.target.play().catch(() => {}) : e.target.pause(); }), { threshold: 0.6 });
    row.current.querySelectorAll("video").forEach((v) => vo.observe(v));
    return () => vo.disconnect();
  }, [reels]);
  useEffect(() => {
    const k = (e) => e.key === "Escape" && setOpen(null);
    document.addEventListener("keydown", k);
    return () => document.removeEventListener("keydown", k);
  }, []);
  if (!reels.length) return null;
  const toy = open && open.toyId && toys.find((t) => t.id === open.toyId);
  return (
    <section id="reels">
      <h2>Toy reels</h2><span className="script">watch toys in action</span>
      <div className="reels" ref={row}>
        {reels.map((r) => (
          <button key={r.id} className="reel" aria-label={`Play ${r.title}`} onClick={() => setOpen(r)}>
            <video src={r.videoUrl + "#t=0.1"} muted loop playsInline preload="metadata" /><span className="rt">▶ {r.title}</span>
          </button>
        ))}
      </div>
      {open && (
        <div id="rm" className="show" role="dialog" aria-modal="true" onClick={(e) => e.target.id === "rm" && setOpen(null)}>
          <div className="rbox">
            <button className="x" aria-label="Close" onClick={() => setOpen(null)}>✕</button>
            <video src={open.videoUrl} controls autoPlay loop playsInline />
            <div className="rinfo"><b>{open.title}</b>{toy && <Link className="btn" to={`/toy/${toy.id}`} onClick={() => setOpen(null)}>Shop {toy.name} · {money(toy.price)}</Link>}</div>
          </div>
        </div>
      )}
    </section>
  );
}

function Offer() {
  const [offer, setOffer] = useState(null); // { title, endsAt } from the admin; nothing means no offer is running
  const [left, setLeft] = useState(0);
  useEffect(() => { // a running sale from the admin Offers tab first, else the manual countdown from Content
    Promise.all([api("/api/offers").catch(() => []), api("/api/offer").catch(() => null)]).then(([list, o]) => {
      const live = (Array.isArray(list) ? list : []).filter((x) => x.live).sort((a, b) => new Date(a.endsAt) - new Date(b.endsAt))[0];
      if (live) setOffer({ title: live.title + " · " + live.label, endsAt: live.endsAt });
      else if (o && o.endsAt) setOffer(o);
    });
  }, []);
  useEffect(() => {
    if (!offer) return;
    const end = new Date(offer.endsAt).getTime();
    const tick = () => { const s = Math.floor((end - Date.now()) / 1000); setLeft(Math.max(0, s)); if (s <= 0) setOffer(null); };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [offer]);
  if (!offer) return null; // no real offer, so no fake countdown
  const p = (n) => String(n).padStart(2, "0");
  const parts = [[Math.floor(left / 86400), "Days"], [Math.floor((left % 86400) / 3600), "Hours"], [Math.floor((left % 3600) / 60), "Mins"], [left % 60, "Secs"]];
  return (
    <div className="offer" id="offer">
      <div className="ph"><img src={px(27705026, 700)} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} /></div>
      <div className="tx">
        <h3>{offer.title || "Special offer"}</h3><span className="script" style={{ margin: 0 }}>hurry, toys are going fast</span>
        <div className="count" aria-label="Offer countdown">{parts.map(([v, l]) => <div key={l}><b>{p(v)}</b><span>{l}</span></div>)}</div>
        <Link className="btn" to="/offers">Shop the sale</Link>
      </div>
    </div>
  );
}

const PRICE_TILES = [[499, "bear"], [699, "blocks"], [999, "car"], [1499, "rocket"]];

function PriceTiles({ toys }) {
  const used = new Set();
  return (
    <section id="budget">
      <h2>Shop by price</h2>
      <div className="ptiles">
        {PRICE_TILES.map(([max, pic]) => {
          const n = toys.filter((t) => t.price <= max).length;
          const real = toys.filter((t) => t.price <= max && t.image).sort((a, b) => b.price - a.price).find((t) => !used.has(t.image));
          if (real) used.add(real.image);
          return (
            <Link key={max} className={"ptile " + pic + (real ? " photo" : "")} to={`/shop?price=0-${max}`}>
              <img src={real ? real.image : `/toys/${pic}.svg`} alt="" referrerPolicy="no-referrer" />
              <b>Under ₹{(max + 1).toLocaleString("en-IN")}</b>
              <small>{n} {n === 1 ? "toy" : "toys"}</small>
            </Link>
          );
        })}
      </div>
    </section>
  );
}

export default function Home() {
  const { toys, tree, loading, err, money } = useStore();
  const loc = useLocation();
  const [shown, setShown] = useState(Infinity); // every toy is listed; photos load as you scroll
  const [allCats, setAllCats] = useState(false);
  const stocked = tree.filter((c) => toys.some((t) => t.category === c.name));
  useEffect(() => { if (loc.hash === "#offer" || loc.hash === "#newarr") document.getElementById(loc.hash.slice(1))?.scrollIntoView(); }, [loc.hash, loading]);
  const newest = useMemo(() => [...toys].sort((a, b) => b.id - a.id), [toys]);
  const [bestIds, setBestIds] = useState([]);
  useEffect(() => { api("/api/toys/bestsellers").then(setBestIds).catch(() => {}); }, []);
  const best = bestIds.map((id) => toys.find((t) => t.id === id)).filter(Boolean).slice(0, 8);
  return (
    <>
      <Banners />
      <PriceTiles toys={toys} />
      {err && <p style={{ textAlign: "center", color: "#c0260c", fontWeight: 600 }}>{err}</p>}

      <section id="shelves">
        <h2>Shop by category</h2><span className="script">Pick a shelf and start exploring</span>
        <div className="cattiles">
          {(allCats ? stocked : stocked.slice(0, 6)).map((c) => {
            const L = toys.filter((t) => t.category === c.name);
            const t = L.find((x) => x.image) || L[0];
            const photo = c.image || t?.image; // the admin's category photo first, else a toy from the category
            const off = maxOff(L);
            const from = L.length ? money(Math.min(...L.map((x) => x.price))) : "";
            return (
              <Link key={c.id} className="ct" to={mHref(c.name)}>
                <span className="cti"><em aria-hidden="true">{t?.emoji || "🧸"}</em>{photo && <img key={photo} src={photo} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}
                  {off > 0 && <span className="ctoff">Up to <strong>{off}%</strong> off</span>}
                  <span className="ctover"><strong>{c.name}</strong>{from && <span>Starting {from}</span>}</span>
                </span>
                <b>{c.name} | {L.length} {L.length === 1 ? "toy" : "toys"}</b>
                <span className="ctgo">Shop now ›</span>
              </Link>
            );
          })}
        </div>
        {stocked.length > 6 && <p style={{ textAlign: "center" }}><button className="btn" aria-expanded={allCats} onClick={() => setAllCats((v) => !v)}>{allCats ? "Show fewer" : "View all categories"}</button></p>}
      </section>

      <section id="by-age">
        <h2>Shop by age</h2><span className="script">Choose the right toys for every stage of childhood</span>
        <div className="age-tiles">
          {AGES.slice(1).map((group, index) => {
            const count = toys.filter((toy) => matchesAgeGroup(toy, group)).length;
            const icons = ["🍼", "🧸", "🎨", "🧩", "🚀", "🎓"];
            return <Link key={group[0]} className="age-tile" to={`/shop?age=${ageKey(group)}`}>
              <span className="age-icon" aria-hidden="true">{icons[index]}{(() => { const list = toys.filter((t) => t.image && matchesAgeGroup(t, group)); const p = list[index % (list.length || 1)]; return p && <img src={p.image} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />; })()}</span>
              <b>{group[0]}</b>
              <small>{count} {count === 1 ? "toy" : "toys"} · Explore →</small>
            </Link>;
          })}
        </div>
      </section>

      <CategoryRows toys={toys} tree={tree} />

      {best.length > 0 && (
        <section id="bestsellers">
          <h2>Best sellers</h2>
          <div className="tiles">{best.slice(0, 6).map((t) => <Tile key={t.id} t={t} />)}</div>
        </section>
      )}

      <Reels />

      <section id="newarr">
        <h2>All toys</h2>
        <div className="tiles">{newest.slice(0, shown).map((t) => <Tile key={t.id} t={t} />)}</div>
        {newest.length > shown && <p style={{ textAlign: "center" }}><button className="btn" onClick={() => setShown((n) => n + 24)}>Show more toys</button></p>}
      </section>

      <Offer />

      <div className="perks">
        <div><em>🚚</em>Fast delivery</div><div><em>🔒</em>Secure payment</div><div><em>🎁</em>Gift ready</div><div><em>🔁</em>Easy returns</div>
      </div>
    </>
  );
}
