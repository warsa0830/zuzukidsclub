import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { useStore, hasColors } from "../context/store.jsx";

/** Checkout suggestions: only toys related to what is already in the bag (same sub-category first, then same category). */
export default function AddMoreToys() {
  const { toys, lines, cart, add, setQty, money, maxPerToy } = useStore();
  const [pick, setPick] = useState("");
  const track = useRef(null);
  const [paused, setPaused] = useState(false);

  // Order is decided once when the page opens, so cards never jump or vanish while the customer is adding toys.
  const [anchor] = useState(() => ({
    cats: [...new Set(lines.map((l) => l.t.category).filter(Boolean))],
    subs: new Set(lines.map((l) => l.t.subCategory).filter(Boolean)),
  }));
  const { cats, subs } = anchor;

  const list = useMemo(() => {
    const rank = (t) => (subs.has(t.subCategory) ? 0 : 1);
    return toys
      .filter((t) => cats.includes(t.category) && (!pick || t.category === pick))
      .sort((a, b) => rank(a) - rank(b));
  }, [toys, cats, subs, pick]);

  // slide automatically every 2.5s; pause while the customer hovers, touches or focuses the strip
  const move = (dir) => {
    const el = track.current; if (!el) return;
    const step = (el.querySelector(".amcard")?.offsetWidth || 160) + 12;
    if (dir > 0 && el.scrollLeft + el.clientWidth >= el.scrollWidth - 8) el.scrollTo({ left: 0, behavior: "smooth" });
    else el.scrollBy({ left: dir * step, behavior: "smooth" });
  };
  useEffect(() => {
    if (paused || list.length < 3) return;
    const id = setInterval(() => move(1), 2500);
    return () => clearInterval(id);
  }, [paused, list.length]); // eslint-disable-line

  if (!list.length) return null;
  const title = cats.length === 1 ? `More ${cats[0]} toys you may like` : "More toys you may like";

  return (
    <div className="addmore">
      <div className="amhead">
        <h3>{title}</h3>
        <Link to={cats.length === 1 ? `/shop?cat=${encodeURIComponent(cats[0])}` : "/shop"}>See all →</Link>
      </div>
      {cats.length > 1 && (
        <div className="amchips">
          <button className={!pick ? "on" : ""} onClick={() => { setPick(""); }}>All related</button>
          {cats.map((c) => <button key={c} className={pick === c ? "on" : ""} onClick={() => { setPick(c); }}>{c}</button>)}
        </div>
      )}
      <div className="amwrap" onMouseEnter={() => setPaused(true)} onMouseLeave={() => setPaused(false)} onTouchStart={() => setPaused(true)} onTouchEnd={() => setTimeout(() => setPaused(false), 4000)} onFocus={() => setPaused(true)} onBlur={() => setPaused(false)}>
      <button type="button" className="amarrow l" aria-label="Previous toys" onClick={() => move(-1)}>‹</button>
      <div className="amgrid" ref={track}>
        {list.map((t) => {
          const sold = t.stock === 0;
          const limit = Math.min(maxPerToy, t.stock == null ? maxPerToy : t.stock);
          return (
            <div className="amcard" key={t.id}>
              <Link to={`/toy/${t.id}`} className="amimg"><span>{t.emoji}</span>{t.image && <img src={t.image} alt={t.name} loading="lazy" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</Link>
              <Link to={`/toy/${t.id}`} className="amname">{t.name}</Link>
              <span className="amprice">{money(t.price)}</span>
              {hasColors(t) && !sold ? (
                <button type="button" className="add" onClick={() => add(t.id, 1, (t.colors.find((c) => c.stock > 0) || t.colors[0]).name)}>+ Add to bag</button>
              ) : cart[t.id] ? (
                <span className="qty amqty"><button type="button" aria-label="Less" onClick={() => setQty(t.id, cart[t.id] - 1)}>−</button> {cart[t.id]} in bag <button type="button" aria-label="More" disabled={cart[t.id] >= limit} title={cart[t.id] >= limit ? (limit < maxPerToy ? "No more in stock" : "Maximum " + maxPerToy + " of each toy") : ""} onClick={() => setQty(t.id, cart[t.id] + 1)}>+</button></span>
              ) : (
                <button type="button" className="add" disabled={sold} onClick={() => add(t.id)} aria-label={`Add ${t.name} to bag`}>{sold ? "Sold out" : "+ Add to bag"}</button>
              )}
            </div>
          );
        })}
      </div>
      <button type="button" className="amarrow r" aria-label="Next toys" onClick={() => move(1)}>›</button>
      </div>
    </div>
  );
}
