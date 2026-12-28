import Stars from "./Stars.jsx";
import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useStore, hasColors, keyOf } from "../context/store.jsx";
import { fmtWhen } from "../utils/util.jsx";

/** One toy in a grid. Toys with several photos fade between them; toys with colours show tappable colour dots and the photos of the chosen colour. */
export default function ToyCard({ toy: t, hot }) {
  const { money, wish, toggleWish, add, setDrawer, cart, capFor, maxPerToy, pinKnown, serviceable, etaText } = useStore();
  const nav = useNavigate();
  const coloured = hasColors(t);
  const [colorName, setColorName] = useState(null);
  const chosen = coloured ? (t.colors.find((c) => c.name === colorName) || t.colors.find((c) => c.stock > 0) || t.colors[0]) : null;
  const all = chosen && chosen.images && chosen.images.length ? chosen.images : (t.images && t.images.length ? t.images : [t.image]);
  const imgs = all.filter(Boolean).slice(0, 3);
  const [i, setI] = useState(0);
  useEffect(() => { setI(0); }, [chosen && chosen.name]);
  useEffect(() => {
    if (imgs.length < 2) return;
    const id = setInterval(() => setI((x) => (x + 1) % imgs.length), 3200 + Math.random() * 900);
    return () => clearInterval(id);
  }, [imgs.length, chosen && chosen.name]); // eslint-disable-line
  const stock = chosen ? chosen.stock : t.stock;
  const sold = t.stock === 0 || stock === 0; // the toy, or the chosen colour, is finished
  const colorKey = keyOf(t.id, chosen && chosen.name);
  const inBag = cart[colorKey] || 0;
  const cap = capFor(t, chosen && chosen.name); // shop limit and real stock together
  const full = !sold && inBag >= cap;
  const addNow = (goBag) => { if (sold) return; if (!full) add(t.id, 1, chosen && chosen.name); if (goBag) nav("/bag"); else if (!full) setDrawer(true); };
  return (
    <article className="card in">
      {t.stock === 0 ? <span className="badge so">Sold out</span> : hot ? <span className="badge">Trending</span> : null}
      <button className="heart" aria-pressed={wish.includes(t.id)} aria-label={`Wishlist ${t.name}`} onClick={() => toggleWish(t.id)}>♥</button>
      <Link className="tl" to={`/toy/${t.id}`} aria-label={`View ${t.name}`}>
        <div className={"thumb" + (imgs.length > 1 ? " cyc" : "")} style={{ "--c": t.color }}>
          <span aria-hidden="true">{t.emoji}</span>
          {imgs.map((s, k) => (
            <img key={s} src={s} alt={k ? "" : t.name} loading="lazy" referrerPolicy="no-referrer" className={k === i ? "on" : ""} onError={(e) => e.currentTarget.remove()} />
          ))}
        </div>
      </Link>
      <div className="body">
        <h3><Link to={`/toy/${t.id}`}>{t.name}</Link></h3>
        {t.ratingCount > 0 && <p className="card-rate"><Stars value={t.ratingAvg} size={13} /> <small>{t.ratingAvg} ({t.ratingCount})</small></p>}
        <span className="age">Ages {t.min}–{t.max}</span>
        {coloured && (
          <div className="cswatch" role="radiogroup" aria-label="Colour">
            {t.colors.map((c) => (
              <button type="button" key={c.name} role="radio" aria-checked={c.name === chosen.name} title={c.name + (c.stock < 1 ? " (sold out)" : "")}
                className={(c.name === chosen.name ? "on " : "") + (c.stock < 1 ? "out" : "")} onClick={() => setColorName(c.name)}><i style={{ background: c.hex }} /></button>
            ))}
            <small>{chosen.name}</small>
          </div>
        )}
        <div className="row">
          <span className="price-wrap"><span className="price">{money(t.price)}</span>{Number(t.mrp)>Number(t.price)&&<><del className="old-price">{money(t.mrp)}</del><span className="discount-pill">{Math.round((t.mrp-t.price)*100/t.mrp)}% OFF</span></>}</span>
          <div className="cbtns">
            <button className="add" disabled={sold} aria-label={`Add ${t.name} to bag`} onClick={() => addNow(false)}>{sold ? "Sold out" : full ? "In bag ✓" : "Add to bag"}</button>
            <button className="add buy" disabled={sold} aria-label={`Buy ${t.name} now`} onClick={() => addNow(true)}>Buy now</button>
          </div>
        </div>
        {t.offerEndsAt && !sold && <p className="dlv-mini offer-end">🔥 Offer ends {fmtWhen(t.offerEndsAt)}</p>}
        {pinKnown && serviceable && etaText && !sold && <p className="dlv-mini">🚚 Delivery by <b>{etaText}</b></p>}
      </div>
    </article>
  );
}
