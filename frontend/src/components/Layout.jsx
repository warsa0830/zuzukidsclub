import { useEffect, useMemo, useRef, useState } from "react";
import PincodeBar from "./PincodeBar.jsx";
import { Link, NavLink, Outlet, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { api, extraDiscount, inr } from "../services/api.js";
import RewardsBar from "./RewardsBar.jsx";
import AnimatedName from "./AnimatedName.jsx";
import { useStore } from "../context/store.jsx";
import { AGES, ageKey, hit, IcCart, IcMenu, IcSearch, IcUser, fmtEta } from "../utils/util.jsx";

const mHref = (c, s) => "/shop?cat=" + encodeURIComponent(c) + (s ? "&sub=" + encodeURIComponent(s) : "");

const TITLES = {
  "/": "ZuzuKidsClub – toys for kids", "/shop": "Shop toys by age and category – ZuzuKidsClub", "/bag": "Your bag – ZuzuKidsClub",
  "/orders": "My orders – ZuzuKidsClub", "/wishlist": "Wishlist – ZuzuKidsClub", "/contact": "Contact us – ZuzuKidsClub",
  "/bulk-enquiry": "Bulk and gift orders – ZuzuKidsClub", "/about": "About us – ZuzuKidsClub", "/privacy-policy": "Privacy policy – ZuzuKidsClub",
  "/terms": "Terms and conditions – ZuzuKidsClub", "/shipping-policy": "Shipping and delivery – ZuzuKidsClub", "/returns-refunds": "Returns and refunds – ZuzuKidsClub", "/cancellation-policy": "Order cancellation – ZuzuKidsClub", "/offers": "Offers – ZuzuKidsClub",
};

export default function Layout() {
  const { user, logout, cur, setCur, lines, toys, tree, money, setDrawer, setLoginOpen, clearCart, setDone } = useStore();
  const loc = useLocation();
  const nav = useNavigate();
  const [sp, setSp] = useSearchParams();
  const [navOpen, setNavOpen] = useState(false);
  const [hush, setHush] = useState(false); // a menu link was clicked: keep the drop-down closed until the mouse leaves the menu bar
  const [searchOpen, setSearchOpen] = useState(false);
  const [q, setQ] = useState("");
  const count = lines.reduce((a, l) => a + l.q, 0);

  useEffect(() => { window.scrollTo(0, 0); setNavOpen(false); if (document.activeElement && document.activeElement.closest && document.activeElement.closest(".hl .menu")) document.activeElement.blur(); }, [loc.pathname, loc.search]); // also when only the filter in the link changes (/shop?age=3-5), so a click in the footer or a menu always lands at the top
  useEffect(() => { if (!loc.pathname.startsWith("/toy/")) document.title = TITLES[loc.pathname] || "ZuzuKidsClub"; }, [loc.pathname]);
  useEffect(() => { document.body.classList.toggle("nav", navOpen); }, [navOpen]);
  const searchBox = useRef(null);
  useEffect(() => { // search closes on Esc or when the customer clicks anywhere outside the search box
    if (!searchOpen) return;
    const close = () => { setSearchOpen(false); setQ(""); };
    const k = (e) => { if (e.key === "Escape") close(); };
    const m = (e) => {
      if (searchBox.current && searchBox.current.contains(e.target)) return;
      if (e.target.closest && e.target.closest('[aria-label="Search"]')) return; // the Search button toggles it itself
      close();
    };
    document.addEventListener("keydown", k);
    document.addEventListener("mousedown", m);
    document.addEventListener("touchstart", m);
    return () => { document.removeEventListener("keydown", k); document.removeEventListener("mousedown", m); document.removeEventListener("touchstart", m); };
  }, [searchOpen]);
  useEffect(() => { if (cur !== "INR") setCur("INR"); }, []); // eslint-disable-line
  useEffect(() => { if (loc.pathname === "/shop") setQ(sp.get("q") || ""); }, [loc.pathname]); // eslint-disable-line

  // coming back from the payment page
  useEffect(() => {
    const o = sp.get("order");
    if (o && loc.pathname === "/") {
      if (sp.get("demo") || sp.get("pay")) { clearCart(); setDone({ orderId: o, method: "ONLINE", demo: !!sp.get("demo") }); }
      nav("/", { replace: true });
    }
  }, []); // eslint-disable-line

  const sugg = useMemo(() => (q.trim() && loc.pathname !== "/shop" ? toys.filter((t) => hit(t, q.trim())).slice(0, 6) : []), [q, toys, loc.pathname]);
  const onSearch = (v) => {
    setQ(v);
    if (loc.pathname === "/shop") { const p = new URLSearchParams(sp); v.trim() ? p.set("q", v.trim()) : p.delete("q"); setSp(p, { replace: true }); }
  };

  return (
    <>
      <header className="hx">
        <button className="ic burger" aria-label="Menu" onClick={() => setNavOpen((v) => !v)}><IcMenu /></button>
        <Link className="logo" to="/"><img className="logo-mark" src="/logo.png" alt="" width="34" height="34" /><AnimatedName /></Link>
        {searchOpen ? (
          <div className="hsearch" ref={searchBox}>
            <form id="sform" role="search" onSubmit={(e) => { e.preventDefault(); if (q.trim() && loc.pathname !== "/shop") nav("/shop?q=" + encodeURIComponent(q.trim())); }}>
          <input id="sinp" autoFocus type="search" value={q} onChange={(e) => onSearch(e.target.value)} placeholder="Try “car under 1000”" autoComplete="off" aria-label="Search toys" />
          <button type="button" className="sclose" aria-label="Close search" onClick={() => { setSearchOpen(false); setQ(""); }}>✕</button>
        </form>
            <div id="sres">
          {sugg.map((t) => (
            <Link key={t.id} className="sr" to={`/toy/${t.id}`} onClick={() => { setQ(""); setSearchOpen(false); }}>
              <span className="srimg">{t.emoji}{t.image && <img src={t.image} alt="" referrerPolicy="no-referrer" onError={(e) => e.currentTarget.remove()} />}</span>
              <span><b>{t.name}</b><br /><small>{t.category}</small></span><span>{money(t.price)}</span>
            </Link>
          ))}
          {sugg.length > 0 && <Link className="sr all" to={"/shop?q=" + encodeURIComponent(q.trim())} onClick={() => setSearchOpen(false)}>See all results for “{q.trim()}” →</Link>}
          {q.trim() && loc.pathname !== "/shop" && sugg.length === 0 && <p className="sr none">No toys found for “{q.trim()}”</p>}
        </div>
          </div>
        ) : (
        <nav className={"hl" + (hush ? " hush" : "")} aria-label="Main" onMouseLeave={() => setHush(false)} onClick={(e) => { if (e.target.closest && e.target.closest(".menu a")) setHush(true); }}>
          <NavLink to="/" end>Home</NavLink>
          <span className="dd megadd">
            <NavLink to="/shop" end>Shop <i>▾</i></NavLink>
            <div className="menu mega">
              <div className="mcol">
                <Link className="mh" to="/shop">Shop by price</Link>
                {[299, 499, 699, 999, 1499].map((m) => <Link key={m} to={`/shop?price=0-${m}`}>Under ₹{(m + 1).toLocaleString("en-IN")}</Link>)}
              </div>
              {tree.map((c) => (
                <div className="mcol" key={c.id}>
                  <Link className="mh" to={mHref(c.name)}>{c.name}</Link>
                  {(c.children || []).map((s) => <Link key={s.id} to={mHref(c.name, s.name)}>{s.name}</Link>)}
                </div>
              ))}
            </div>
          </span>
          <span className="dd">
            <Link to="/shop">By age <i>▾</i></Link>
            <div className="menu">{AGES.slice(1).map((g) => <Link key={ageKey(g)} to={`/shop?age=${ageKey(g)}`}>{g[0]}</Link>)}</div>
          </span>
          <span className="dd">
            <Link to="/shop?cat=Gifting">Gifting <i>▾</i></Link>
            <div className="menu">
              <Link to="/shop?cat=Gifting">All gifts</Link>
              <Link to="/shop?cat=Gifting&sub=Return%20Gifts">Return gifts</Link>
              <Link to="/shop?cat=Gifting&sub=Birthday%20Gifts">Birthday gifts</Link>
            </div>
          </span>
          <Link to="/shop?view=trending">Trending</Link>
          <NavLink to="/offers">Offers</NavLink>
          <NavLink to="/contact">Contact</NavLink>
          <NavLink className="mo" to="/about">About</NavLink>
          <NavLink className="mo" to="/bulk-enquiry">Bulk orders</NavLink>
        </nav>
        )}
        <div className="hr">
          <div className="icons">
            <button className="pbtn" aria-label="Search" title="Search toys" onClick={() => setSearchOpen((v) => !v)}><span className="pico"><IcSearch /></span><span className="plbl">Search</span></button>
            {user ? (
              <span className="dd pp">
                <button className="pbtn" aria-label="Profile" aria-haspopup="true"><span className="pico"><IcUser /></span><span className="plbl">Profile</span></button>
                <div className="menu">
                  <p className="phello">Hi, {user.name}</p>
                  <Link to="/orders">My orders</Link>
                  {user.role === "ADMIN" && <a href="/admin">Admin panel</a>}
                  <button className="plo" onClick={logout}>Logout</button>
                </div>
              </span>
            ) : (
              <button className="pbtn" aria-label="Login / Register" onClick={() => setLoginOpen(true)}><span className="pico"><IcUser /></span><span className="plbl">Profile</span></button>
            )}
            <button className="pbtn" aria-label="Open cart" title="Your cart" onClick={() => setDrawer(true)}><span className="pico"><IcCart />{count > 0 && <span className="cnt">{count > 99 ? "99+" : count}</span>}</span><span className="plbl">Cart</span></button>
          </div>
        </div>
      </header>

      <main><Outlet /></main>

      <footer className="ft2 ft3">
        <svg className="fwave" viewBox="0 0 1440 60" preserveAspectRatio="none" aria-hidden="true"><path d="M0 30C240 70 480 0 720 30S1200 60 1440 20V0H0Z" fill="#f3f6ff" /></svg>
        <div className="f3news">
          <div><h3>🎁 Join the ZuzuKidsClub</h3><p>New toy alerts and special offers, straight to your inbox.</p></div>
          <Newsletter />
        </div>
        <div className="f3grid">
          <div>
            <Link className="logo" to="/"><img className="logo-mark" src="/logo.png" alt="" width="34" height="34" /><AnimatedName /></Link>
            <p>Happy, playful toys for little hands, delivered to your door.</p>
            <div className="f3soc"><a href="#" style={{ "--c": "#e8458b" }}>📸 Instagram</a><a href="#" style={{ "--c": "#e0402a" }}>▶ YouTube</a><a href="https://wa.me/910000000000" target="_blank" rel="noopener noreferrer" style={{ "--c": "#17a85a" }}>💬 WhatsApp</a></div>
          </div>
          <div>
            <h4>Shop</h4>
            <div className="f3links">
              <Link to="/shop">All toys</Link><Link to="/shop?view=trending">Trending</Link>
              {tree.map((c) => <Link key={c.id} to={mHref(c.name)}>{c.name}</Link>)}
            </div>
          </div>
          <div>
            <h4>Help</h4>
            <div className="f3links">
              <Link to="/contact">Contact us</Link><Link to="/bulk-enquiry">Bulk orders</Link><Link to="/orders">My orders</Link>
              <Link to="/offers">Offers</Link><Link to="/shipping-policy">Shipping &amp; delivery</Link><Link to="/returns-refunds">Returns &amp; refunds</Link>
              <Link to="/cancellation-policy">Order cancellation</Link><Link to="/privacy-policy">Privacy policy</Link><Link to="/terms">Terms &amp; conditions</Link>
            </div>
          </div>
          <div>
            <h4>Visit us</h4>
            <p>📍 ANP ATLANTIS, Pune, Maharashtra<br />✉ warsa0830@gmail.com<br />📞 +91 00000 00000</p>
            <p className="pay-chips"><span>UPI</span><span>Cards</span><span>Netbanking</span><span>Cash on delivery</span></p>
          </div>
        </div>
        <p className="f2bot">© ZuzuKidsClub · Photos from Pexels · <a href="/admin-login">Staff</a></p>
      </footer>

      <BagDrawer />
      <LoginModal />
      <DoneModal />
      <a className="fab wa" href="https://wa.me/910000000000" target="_blank" rel="noopener noreferrer" aria-label="Chat on WhatsApp">💬 WhatsApp us</a>
    </>
  );
}

function Newsletter() {
  const [ok, setOk] = useState(false);
  if (ok) return <b>🎉 Thank you for subscribing!</b>;
  // demo: add an API endpoint to store the emails
  return (
    <form className="nl" onSubmit={(e) => { e.preventDefault(); setOk(true); }}>
      <input type="email" placeholder="Your email" aria-label="Email" required /><button className="btn">Subscribe</button>
    </form>
  );
}

function BagDrawer() {
  const { drawer, setDrawer, lines, subtotal, setQty, settings, pinKnown, deliveryCharge, maxPerToy } = useStore();
  useEffect(() => { document.body.classList.toggle("open", drawer); }, [drawer]);
  const dl = deliveryCharge;
  const disc = extraDiscount(subtotal, settings);
  return (
    <>
      <div id="veil" onClick={() => setDrawer(false)} />
      <aside id="drawer" aria-label="Bag">
        <h2><span>Your bag</span><button className="ic" aria-label="Close" onClick={() => setDrawer(false)}>✕</button></h2>
        <div id="dbody">
          {lines.length > 0 && <RewardsBar subtotal={subtotal} />}
          {lines.length === 0 && <p>Your bag is empty.</p>}
          {lines.map((l) => (
            <div className="line" key={l.key}>
              <span>{l.t.emoji}</span><b>{l.t.name}{l.color && <small className="clr"> · {l.color}</small>}</b>
              <span className="qty"><button aria-label="Less" onClick={() => setQty(l.t.id, l.q - 1, l.color)}>−</button> {l.q} <button aria-label="More" disabled={l.q >= l.cap} title={l.q >= l.cap ? (l.cap < maxPerToy ? "No more in stock" : "Maximum " + maxPerToy + " of each toy") : ""} onClick={() => setQty(l.t.id, l.q + 1, l.color)}>+</button></span>
              <span>{inr(l.t.price * l.q)}</span>
            </div>
          ))}
        </div>
        <div id="dfoot">
          {lines.length > 0 && (
            <>
              <div className="r"><span>Items total</span><span>{inr(subtotal)}</span></div>
              {disc > 0 && <div className="r disc"><span>Extra discount</span><span>− {inr(disc)}</span></div>}
              <div className="r"><span>Delivery charges</span><span>{dl ? inr(dl) + (pinKnown ? "" : " *") : "FREE"}</span></div>
              {dl > 0 && !pinKnown && <p className="hint">* Final charge depends on your pincode</p>}
              <PincodeBar />
              <div className="r tot"><span>Total</span><span>{inr(subtotal - disc + dl)}</span></div>
              <Link className="pay" to="/bag" onClick={() => setDrawer(false)} style={{ display: "block", textAlign: "center", textDecoration: "none" }}>View bag &amp; checkout</Link>
            </>
          )}
        </div>
      </aside>
    </>
  );
}

function LoginModal() {
  const { loginOpen, setLoginOpen, saveSession } = useStore();
  const [f, setF] = useState({ login: "", password: "" });
  const [err, setErr] = useState("");
  useEffect(() => {
    const k = (e) => { if (e.key === "Escape") setLoginOpen(false); };
    document.addEventListener("keydown", k);
    return () => document.removeEventListener("keydown", k);
  }, [setLoginOpen]);
  if (!loginOpen) return null;
  const submit = async (e) => {
    e.preventDefault(); setErr("");
    try {
      const d = await api("/api/auth/login", { method: "POST", body: f });
      saveSession(d); setLoginOpen(false);
      if (d.user.role === "ADMIN") window.location.href = "/admin";
    } catch (x) { setErr(x.message); }
  };
  return (
    <div id="lm" className="show" role="dialog" aria-modal="true" aria-label="Sign in" onClick={(e) => e.target.id === "lm" && setLoginOpen(false)}>
      <div className="lbox">
        <button className="x" aria-label="Close" onClick={() => setLoginOpen(false)}>✕</button>
        <h3>Sign in</h3>
        <form onSubmit={submit}>
          <label>Email or mobile number *<input autoFocus value={f.login} onChange={(e) => setF({ ...f, login: e.target.value })} autoComplete="username" required /></label>
          <label>Password *<input type="password" value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} autoComplete="current-password" required /></label>
          <p role="alert" style={{ color: "#c0260c", fontWeight: 600, minHeight: "1.3em", margin: "8px 0 0" }}>{err}</p>
          <p><button className="btn" style={{ width: "100%" }}>Log in</button></p>
        </form>
        <p style={{ textAlign: "center" }}><Link to="/forgot" onClick={() => setLoginOpen(false)}>Lost your password?</Link></p>
        <p style={{ textAlign: "center" }}>No account yet? <Link to="/login?tab=reg" onClick={() => setLoginOpen(false)}><b>Create an Account</b></Link></p>
      </div>
    </div>
  );
}

function DoneModal() {
  const { done, setDone } = useStore();
  if (!done) return null;
  const cod = done.method === "COD";
  return (
    <div id="done" className="show" role="dialog" aria-modal="true" aria-label="Order confirmation">
      <div className="dbox">
        <div className="tick">✓</div>
        <h3>{cod ? "Order placed!" : "Thank you!"}</h3>
        <p className="oid">Order <b>{done.orderId}</b></p>
        {done.total != null && (
          <div className="dsum">
            <div className="r"><span>Items total</span><span>{inr(done.subtotal)}</span></div>
            {done.discount - (done.couponDiscount || 0) > 0 && <div className="r disc"><span>Extra discount</span><span>− {inr(done.discount - (done.couponDiscount || 0))}</span></div>}
            {done.couponDiscount > 0 && <div className="r disc"><span>Coupon {done.couponCode}</span><span>− {inr(done.couponDiscount)}</span></div>}
            <div className="r"><span>Delivery charges</span><span>{done.delivery ? inr(done.delivery) : "FREE"}</span></div>
            {done.codFee > 0 && <div className="r"><span>Cash on delivery charge</span><span>{inr(done.codFee)}</span></div>}
            <div className="r tot"><span>{cod ? "Pay on delivery" : "Total"}</span><span>{inr(done.total)}</span></div>
          </div>
        )}
        {done.etaDate && <p>Expected delivery by <b>{fmtEta(done.etaDate)}</b>.</p>}
        <p>{cod ? <>Please keep <b>{inr(done.total)}</b> ready for cash on delivery.</> : "We confirm your order as soon as the payment reaches us. You can see the status under My Orders."}{done.etaDays != null && <> Usual delivery time: about {done.etaDays} days.</>}{done.demo && <small> (Demo mode)</small>}</p>
        <Link className="btn" to="/shop" onClick={() => setDone(null)}>Continue shopping</Link>
        <p><Link to="/shop?view=trending" onClick={() => setDone(null)} style={{ color: "var(--rose2)", fontWeight: 600 }}>Browse trending toys</Link> · <Link to="/offers" onClick={() => setDone(null)} style={{ color: "var(--rose2)", fontWeight: 600 }}>See offers</Link></p>
        <p><Link to="/orders" onClick={() => setDone(null)} style={{ color: "var(--rose2)", fontWeight: 600 }}>View my orders</Link></p>
      </div>
    </div>
  );
}
