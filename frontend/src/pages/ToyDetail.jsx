import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { useStore, hasColors, keyOf } from "../context/store.jsx";
import { ytEmbed, fmtWhen } from "../utils/util.jsx";
import ToyCard from "../components/ToyCard.jsx";
import CouponCards from "../components/CouponCards.jsx";
import DeliveryBox from "../components/DeliveryBox.jsx";
import ProductReviews from "../components/ProductReviews.jsx";
import Stars from "../components/Stars.jsx";

function Video({ url }) {
  const yt = ytEmbed(url);
  return (
    <div className="vwrap">
      {yt ? <iframe src={yt} title="Product video" allow="accelerometer; encrypted-media; picture-in-picture; fullscreen" allowFullScreen loading="lazy" />
        : <video src={url} controls playsInline preload="metadata" />}
    </div>
  );
}

export default function ToyDetail() {
  const { id } = useParams();
  const nav = useNavigate();
  const { toys, loading, money, add, setDrawer, wish, toggleWish, cart, capFor, maxPerToy } = useStore();
  const t = toys.find((x) => x.id === +id);
  const [gi, setGi] = useState(0);
  const [qty, setQty] = useState(1);
  const [tab, setTab] = useState("desc");
  const [swipe, setSwipe] = useState(null);
  const [colorName, setColorName] = useState(null);

  useEffect(() => { setGi(0); setQty(1); setTab("desc"); setColorName(null); }, [id]);
  useEffect(() => { if (t) document.title = t.name + " – ZuzuKidsClub"; }, [t]);
  const coloured = hasColors(t);
  // the chosen colour: the one the customer tapped, else the first colour that is in stock
  const chosen = coloured ? (t.colors.find((c) => c.name === colorName) || t.colors.find((c) => c.stock > 0) || t.colors[0]) : null;
  const baseImgs = t ? (t.images && t.images.length ? t.images : [t.image].filter(Boolean)) : [];
  const im = chosen && chosen.images && chosen.images.length ? chosen.images : baseImgs;
  useEffect(() => {
    const k = (e) => {
      if (im.length < 2 || /INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName)) return;
      if (e.key === "ArrowLeft") setGi((g) => (g - 1 + im.length) % im.length);
      if (e.key === "ArrowRight") setGi((g) => (g + 1) % im.length);
    };
    document.addEventListener("keydown", k);
    return () => document.removeEventListener("keydown", k);
  }, [im.length]);

  if (!t) return <section className="pd"><p>{loading ? "Loading…" : <>Toy not found. <Link to="/shop">Back to shop</Link></>}</p></section>;

  const vid = t.videoUrl && t.videoUrl.trim();
  const stock = coloured ? chosen.stock : t.stock; // stock of the chosen colour
  const sold = stock === 0;
  const colorKey = keyOf(t.id, chosen && chosen.name);
  const inBag = cart[colorKey] || 0;
  const cap = capFor(t, chosen && chosen.name); // most of this colour the bag may hold: shop limit AND real stock
  const room = Math.max(0, cap - inBag); // how many more fit in the bag
  const buyMax = Math.min(maxPerToy, stock == null ? maxPerToy : stock);
  const avail = sold ? "Out of stock" : stock != null && stock <= 5 ? `Only ${stock} left` : "In stock";
  const go = (d) => setGi((g) => (g + d + im.length) % im.length);
  const more = [...toys.filter((x) => x.category === t.category && x.id !== t.id), ...toys.filter((x) => x.category !== t.category && x.id !== t.id)].slice(0, 4);

  return (
    <>
      <section className="pd">
        <div className="gal">
          <div className="big" data-e={t.emoji}
            onTouchStart={(e) => setSwipe(e.touches[0].clientX)}
            onTouchEnd={(e) => { if (swipe != null && Math.abs(e.changedTouches[0].clientX - swipe) > 40 && im.length > 1) go(e.changedTouches[0].clientX < swipe ? 1 : -1); setSwipe(null); }}>
            {im[gi] && <img key={im[gi]} src={im[gi]} alt={t.name} referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}
            {im.length > 1 && (<>
              <button className="gnav gprev" aria-label="Previous photo" onClick={() => go(-1)}>‹</button>
              <button className="gnav gnext" aria-label="Next photo" onClick={() => go(1)}>›</button>
              <span className="gcount">{gi + 1} / {im.length}</span>
            </>)}
          </div>
          <div className="thumbs">
            {im.map((s, i) => <button key={s} className="th" aria-pressed={i === gi} aria-label={`Photo ${i + 1}`} onClick={() => setGi(i)}><img src={s} alt="" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} /></button>)}
          </div>
        </div>

        <div className="info">
          <Link className="crumb" to={"/shop?cat=" + encodeURIComponent(t.category)}>← {t.category}</Link>
          <h1>{t.name}</h1>
          {t.ratingCount > 0 && <a className="rvw-head" href="#reviews"><Stars value={t.ratingAvg} size={18} /> <b>{t.ratingAvg}</b> <span>({t.ratingCount} review{t.ratingCount === 1 ? "" : "s"})</span></a>}
          <span className="age">Ages {t.min}–{t.max}</span>{t.trending && <> <span className="badge" style={{ position: "static" }}>Trending</span></>}
          <div className="detail-price"><p className="price" style={{ fontSize: "1.8rem", margin: "8px 0" }}>{money(t.price)}</p>{Number(t.mrp)>Number(t.price)&&<><del className="old-price">{money(t.mrp)}</del><span className="discount-pill">{Math.round((t.mrp-t.price)*100/t.mrp)}% OFF</span></>}</div>
          {t.offerEndsAt && <p className="offer-line">🔥 <b>{t.offerTitle}</b> · offer ends <b>{fmtWhen(t.offerEndsAt)}</b></p>}
          <DeliveryBox />
          <CouponCards toyId={t.id} />
          {coloured && (
            <div className="clrpick" role="radiogroup" aria-label="Colour">
              <b>Colour: <span>{chosen.name}</span></b>
              <div className="clropts">
                {t.colors.map((c) => (
                  <button type="button" key={c.name} role="radio" aria-checked={c.name === chosen.name} className={"clropt" + (c.name === chosen.name ? " on" : "") + (c.stock < 1 ? " out" : "")}
                    onClick={() => { setColorName(c.name); setGi(0); setQty(1); }} title={c.stock < 1 ? c.name + " – sold out" : c.name}>
                    <i style={{ background: c.hex }} />{c.name}{c.stock < 1 && <small>Sold out</small>}
                  </button>
                ))}
              </div>
            </div>
          )}
          <ul className="feat">{(t.features || []).map((f) => <li key={f}>{f}</li>)}</ul>
          <p className="note2">{avail}</p>
          {!sold && <p className="note2">{buyMax < maxPerToy ? `Only ${buyMax} available, so you can buy ${buyMax === 1 ? "1" : "up to " + buyMax}` : `You can buy up to ${maxPerToy} of each toy`}{inBag > 0 ? ` · ${inBag} already in your bag` : ""}.</p>}
          <div className="buy">
            <span className="qty"><button aria-label="Less" onClick={() => setQty((q) => Math.max(1, q - 1))}>−</button> <b>{Math.max(1, Math.min(qty, room || 1))}</b> <button aria-label="More" disabled={qty >= room} onClick={() => setQty((q) => Math.min(Math.max(1, room), q + 1))}>+</button></span>
            <button className="btn addbag" disabled={sold || room <= 0} onClick={() => { add(t.id, Math.min(qty, room), chosen && chosen.name); setQty(1); setDrawer(true); }}>{sold ? "Sold out" : room <= 0 ? (cap < maxPerToy ? "All available in bag" : `Max ${maxPerToy} in bag`) : "Add to bag"}</button>
            <button className="btn buynow" disabled={sold || (room <= 0 && inBag <= 0)} onClick={() => { if (room > 0) add(t.id, Math.min(qty, room), chosen && chosen.name); nav("/bag"); }}>Buy now</button>
            <button className="heart in" aria-pressed={wish.includes(t.id)} aria-label="Wishlist" onClick={() => toggleWish(t.id)}>♥</button>
          </div>
          <p className="note2">🚚 Free delivery over ₹999 · 💵 Cash on delivery available · 🔁 Easy returns</p>
        </div>

        <div className="ptabs">
          <div className="ptab-bar" role="tablist">
            <button role="tab" className="pt" aria-selected={tab === "desc"} onClick={() => setTab("desc")}>Description</button>
            <button role="tab" className="pt" aria-selected={tab === "det"} onClick={() => setTab("det")}>Details</button>
            {vid && <button role="tab" className="pt" aria-selected={tab === "vid"} onClick={() => setTab("vid")}>▶ Video</button>}
          </div>
          {tab === "desc" && <div className="pp"><p>{t.description || "No description yet."}</p></div>}
          {tab === "det" && (
            <div className="pp"><table className="spec"><tbody>
              <tr><th>Category</th><td>{t.category}{t.subCategory ? " › " + t.subCategory : ""}</td></tr>
              <tr><th>Suitable for</th><td>Ages {t.min} to {t.max}</td></tr>
              {t.sku && <tr><th>Product code</th><td>{t.sku}</td></tr>}
              <tr><th>Availability</th><td>{avail}</td></tr>
              <tr><th>Delivery</th><td>Free delivery over ₹999 · Cash on delivery available</td></tr>
              <tr><th>Returns</th><td>See our <Link to="/returns-refunds">returns &amp; refunds</Link> policy</td></tr>
            </tbody></table></div>
          )}
          {tab === "vid" && vid && <div className="pp"><Video url={vid} /></div>}
        </div>
      </section>

      <ProductReviews toyId={t.id} />

      <section>
        <h2>You may also like</h2><span className="script">more toys kids love</span>
        <div className="grid">{more.map((x) => <ToyCard key={x.id} toy={x} />)}</div>
      </section>
    </>
  );
}
