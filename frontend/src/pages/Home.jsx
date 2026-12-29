import ToyCard from "../components/ToyCard.jsx";
import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";
import { fixLink, AGES, ageKey, matchesAgeGroup, maxOff } from "../utils/util.jsx";

const px = (i, w = 1400) => `https://images.pexels.com/photos/${i}/pexels-photo-${i}.jpeg?auto=compress&cs=tinysrgb&w=${w}`;
const DEFAULT_BANNERS = [["01-all-toys", "All toys", "/shop"], ["02-under-1000", "Toys under ₹1,000", "/shop?price=0-999"], ["13-gifting", "Gifts", "/shop?cat=Gifting"]]
  .map(([f, title, linkUrl]) => ({ title, linkUrl, mediaUrl: `/banners/${f}.jpg`, mobileUrl: `/banners/${f}-phone.jpg` }));
const calm = () => window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
const mHref = (c) => "/shop?cat=" + encodeURIComponent(c);

function usePhotos(toys, tree) {
  return [...new Set([...tree.map((c) => c.image), ...toys.map((t) => t.image)].filter((u) => u && !u.startsWith("/demo/")))];
}

/** Banner slider. Pictures and links come from Admin > Content > Banners; the whole picture is clickable. */
function Banners() {
  const [admin, setAdmin] = useState(null);
  const [i, setI] = useState(0);
  const [paused, setPaused] = useState(false);
  useEffect(() => { api("/api/banners").then(setAdmin).catch(() => setAdmin([])); }, []);
  const top = (admin || []).filter((b) => !b.placement);
  const list = admin === null ? [] : top.length ? top : DEFAULT_BANNERS;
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



/** Admin banners that have a fixed place on the page, by place name. */
function usePlaced() {
  const [map, setMap] = useState({});
  useEffect(() => { api("/api/banners").then((l) => setMap(Object.fromEntries(l.filter((b) => b.placement && b.mediaType !== "VIDEO").map((b) => [b.placement, b])))).catch(() => {}); }, []);
  return map;
}

/** "Banner with tiles" from admin: a wide photo, then up to six tiles from the category in the banner's link. */
function MidBanner({ b, toys, tree, plain }) {
  if (!b) return null;
  const link = fixLink(b.linkUrl) || "/shop";
  const cat = tree.find((c) => c.name === new URLSearchParams(link.split("?")[1] || "").get("cat"));
  const types = (cat?.children || []).map((s) => {
    const L = toys.filter((t) => t.category === cat.name && t.subCategory === s.name);
    return L.length && { name: s.name, pic: L.find((t) => t.image)?.image, emoji: L[0].emoji, to: `${mHref(cat.name)}&sub=${encodeURIComponent(s.name)}` };
  }).filter(Boolean);
  const tiles = (cat ? types : tree.filter((c) => c.image).map((c) => ({ name: c.name, pic: c.image, to: mHref(c.name) }))).slice(0, 6);
  const media = <picture>{b.mobileUrl && <source media="(max-width: 700px)" srcSet={b.mobileUrl} />}<img src={b.mediaUrl} alt={b.title} loading="lazy" referrerPolicy="no-referrer" /></picture>;
  return (
    <section className="mid">
      {link.startsWith("/") ? <Link className="midpic" to={link}>{media}</Link> : <a className="midpic" href={link}>{media}</a>}
      {!plain && tiles.length > 0 && (
        <div className="midtiles">{tiles.map((x) => (
          <Link key={x.name} className="tile" to={x.to}>
            <span><em aria-hidden="true">{x.emoji || "🧸"}</em>{x.pic && <img src={x.pic} alt="" loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</span>
            <b>{x.name} ›</b>
          </Link>
        ))}</div>
      )}
    </section>
  );
}

/** One sliding row of product cards, all the same size, with previous and next arrows. */
function Slider({ list, badge }) {
  const track = useRef(null);
  const move = (dir) => track.current.scrollBy({ left: dir * track.current.clientWidth, behavior: "smooth" });
  return (
    <div className="pslider">
      <button className="parrow prev" aria-label="Previous toys" onClick={() => move(-1)}>‹</button>
      <div className="ptrack" ref={track}>
        {list.slice(0, 12).map((t) => (
          <div className="pitem" key={t.id}>
            {badge && <span className="pbadge">{badge}</span>}
            <ToyCard toy={t} />
          </div>
        ))}
      </div>
      <button className="parrow next" aria-label="Next toys" onClick={() => move(1)}>›</button>
    </div>
  );
}

/** Tabbed slider plus two product rows. */
function ProductRows({ toys, best, newest }) {
  const sub = (name) => toys.filter((t) => t.subCategory === name);
  const trending = toys.filter((t) => t.trending);
  const tabs = [
    ["New arrivals", newest, "/shop?view=new", "New arrival"],
    ["Best sellers", best, "/shop?view=best", "Best seller"],
    ["Birthday gifts", sub("Birthday Gifts"), "/shop?cat=Gifting&sub=Birthday%20Gifts"],
    ["Return gifts", sub("Return Gifts"), "/shop?cat=Gifting&sub=Return%20Gifts"],
    ["Trending", trending, "/shop?view=trending", "Trending"],
  ].filter((t) => t[1].length);
  const [pick, setPick] = useState("");
  const tab = tabs.find((t) => t[0] === pick) || tabs[0];
  const recommended = [...new Set([...best, ...trending, ...newest.slice().reverse()])];
  const budget = toys.filter((t) => t.price <= 999);
  if (!tab) return null;
  return (
    <>
      <section id="perfect">
        <h2>Find the perfect toy</h2>
        <div className="ptabs">
          {tabs.map((t) => <button key={t[0]} aria-pressed={t === tab} onClick={() => setPick(t[0])}>{t[0]}</button>)}
          <Link to={tab[2]}>View all</Link>
        </div>
        <Slider key={tab[0]} list={tab[1]} badge={tab[3]} />
      </section>
      {[["recommended", "Recommended for you", recommended, "/shop"], ["under999", "Toys under ₹999", budget, "/shop?price=0-999"]].map(([id, title, list, to]) => list.length > 0 && (
        <section id={id} key={id}>
          <div className="phead"><h2>{title}</h2><Link to={to}>View all</Link></div>
          <Slider list={list} />
        </section>
      ))}
    </>
  );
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
  const { tree } = useStore();
  const photos = usePhotos(toys, tree);
  return (
    <section id="budget">
      <h2>Shop by price</h2>
      <div className="ptiles">
        {PRICE_TILES.map(([max, pic]) => {
          const n = toys.filter((t) => t.price <= max).length;
          const real = photos[PRICE_TILES.findIndex((p) => p[0] === max) % (photos.length || 1)];
          return (
            <Link key={max} className={"ptile " + pic + (real ? " photo" : "")} to={`/shop?price=0-${max}`}>
              <img src={real || `/toys/${pic}.svg`} alt="" referrerPolicy="no-referrer" />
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
  const [allCats, setAllCats] = useState(false);
  const [mids, setMids] = useState([]);
  // any number of plain banners above a section, in the admin's order
  const above = (spot) => mids.filter((b) => b.placement === "Above: " + spot).map((b) => <MidBanner key={b.id} b={b} toys={toys} tree={tree} plain />);
  useEffect(() => { api("/api/banners").then((l) => setMids(l.filter((b) => (b.placement === "Section" || b.placement?.startsWith("Above: ")) && b.mediaType !== "VIDEO"))).catch(() => {}); }, []);
  const placed = usePlaced();
  const photos = usePhotos(toys, tree);
  const stocked = tree.filter((c) => toys.some((t) => t.category === c.name));
  useEffect(() => { if (loc.hash === "#offer" || loc.hash === "#newarr") document.getElementById(loc.hash.slice(1))?.scrollIntoView(); }, [loc.hash, loading]);
  const newest = useMemo(() => [...toys].sort((a, b) => b.id - a.id), [toys]);
  const [bestIds, setBestIds] = useState([]);
  useEffect(() => { api("/api/toys/bestsellers").then(setBestIds).catch(() => {}); }, []);
  const best = bestIds.map((id) => toys.find((t) => t.id === id)).filter(Boolean).slice(0, 8);
  return (
    <div className="home">
      <Banners />
      {above("Shop by price")}
      <PriceTiles toys={toys} />
      <MidBanner b={mids.filter((b) => b.placement === "Section")[0]} toys={toys} tree={tree} />
      {err && <p style={{ textAlign: "center", color: "#c0260c", fontWeight: 600 }}>{err}</p>}

      {above("Shop by category")}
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

      <MidBanner b={mids.filter((b) => b.placement === "Section")[1]} toys={toys} tree={tree} />

      {above("Shop by age")}
      <section id="by-age">
        <h2>Shop by age</h2><span className="script">Choose the right toys for every stage of childhood</span>
        <div className="age-tiles">
          {AGES.slice(1).map((group, index) => {
            const count = toys.filter((toy) => matchesAgeGroup(toy, group)).length;
            const icons = ["🍼", "🧸", "🎨", "🧩", "🚀", "🎓"];
            return <Link key={group[0]} className="age-tile" to={`/shop?age=${ageKey(group)}`}>
              <span className="age-icon" aria-hidden="true">{["👶", "🧒", "👧", "👦", "🧑", "🧑‍🎓"][index % 6]}{(placed["Age: " + group[0]]?.mediaUrl || photos.length > 0) && <img src={placed["Age: " + group[0]]?.mediaUrl || photos[(index + 2) % photos.length]} alt="" loading="lazy" referrerPolicy="no-referrer" />}</span>
              <b>{group[0]}</b>
              <small>{count} {count === 1 ? "toy" : "toys"} · Explore →</small>
            </Link>;
          })}
        </div>
      </section>

      {above("Picture boxes")}
      <ProductRows toys={toys} best={best} newest={newest} />
      {mids.filter((b) => b.placement === "Section").slice(2).map((b) => <MidBanner key={b.id} b={b} toys={toys} tree={tree} />)}

      {above("Reels and offer")}
      <Reels />


      <Offer />

      <div className="perks">
        <div><em>🚚</em>Fast delivery</div><div><em>🔒</em>Secure payment</div><div><em>🎁</em>Gift ready</div><div><em>🔁</em>Easy returns</div>
      </div>
    </div>
  );
}
