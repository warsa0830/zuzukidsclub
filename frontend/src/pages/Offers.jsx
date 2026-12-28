import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";
import { fmtWhen } from "../utils/util.jsx";
import ToyCard from "../components/ToyCard.jsx";

const p2 = (n) => String(n).padStart(2, "0");

/** Live countdown to a moment: days, hours, minutes, seconds. */
function Countdown({ endsAt }) {
  const [left, setLeft] = useState(() => Math.max(0, Math.floor((new Date(endsAt).getTime() - Date.now()) / 1000)));
  useEffect(() => {
    const end = new Date(endsAt).getTime();
    const tick = () => setLeft(Math.max(0, Math.floor((end - Date.now()) / 1000)));
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [endsAt]);
  const parts = [[Math.floor(left / 86400), "Days"], [Math.floor((left % 86400) / 3600), "Hours"], [Math.floor((left % 3600) / 60), "Mins"], [left % 60, "Secs"]];
  return <div className="count" aria-label="Offer countdown">{parts.map(([v, l]) => <div key={l}><b>{p2(v)}</b><span>{l}</span></div>)}</div>;
}

/**
 * The Offers page (/offers). Every running sale has its own block: what the discount is, when it ends (with a live countdown)
 * and the toys that are in it at their offer price. Sales that start within two weeks are listed as "starts on".
 */
export default function Offers() {
  const { toys } = useStore();
  const [offers, setOffers] = useState([]);
  const [loaded, setLoaded] = useState(false);
  const [legacy, setLegacy] = useState(null); // the manual countdown from the admin Content tab
  const [, tick] = useState(0);

  useEffect(() => {
    api("/api/offers").then((l) => setOffers(Array.isArray(l) ? l : [])).catch(() => {}).finally(() => setLoaded(true));
    api("/api/offer").then((o) => { if (o && o.endsAt && new Date(o.endsAt).getTime() > Date.now()) setLegacy(o); }).catch(() => {});
    const id = setInterval(() => tick((n) => n + 1), 30000); // an offer that has just ended disappears without a refresh
    return () => clearInterval(id);
  }, []);

  const now = Date.now();
  const shown = offers.filter((o) => new Date(o.endsAt).getTime() > now);
  const picks = toys.filter((t) => t.trending).slice(0, 8);
  const popular = picks.length ? picks : toys.slice(0, 8);

  return (
    <section>
      <h2 className="plain">Offers</h2>
      <span className="script">special deals for little ones</span>

      {shown.map((o) => {
        const live = new Date(o.startsAt).getTime() <= now;
        const set = new Set(o.toyIds);
        const items = toys.filter((t) => set.has(t.id));
        return (
          <div className="offer-block" key={o.id}>
            <div className="offer-head">
              <div>
                <h3>{o.title}</h3>
                <span className="offer-pill">{o.label}</span>
                {!live && <span className="offer-soon">Starts {fmtWhen(o.startsAt)}</span>}
              </div>
              {live ? (
                <div className="offer-time">
                  <small>Offer ends <b>{fmtWhen(o.endsAt)}</b></small>
                  <Countdown endsAt={o.endsAt} />
                </div>
              ) : (
                <div className="offer-time"><small>Runs until <b>{fmtWhen(o.endsAt)}</b></small></div>
              )}
            </div>
            {items.length > 0
              ? <div className="grid">{items.map((t) => <ToyCard key={t.id} toy={t} />)}</div>
              : <p className="hint">The toys in this offer are not available right now.</p>}
          </div>
        );
      })}

      {shown.length === 0 && legacy && (
        <div className="offer" style={{ margin: "24px 0 0" }}>
          <div className="tx" style={{ gridColumn: "1 / -1" }}>
            <h3>{legacy.title || "Special offer"}</h3><span className="script" style={{ margin: 0 }}>hurry, toys are going fast</span>
            <Countdown endsAt={legacy.endsAt} />
            <Link className="btn" to="/shop?view=trending">Shop the sale</Link>
          </div>
        </div>
      )}

      {shown.length === 0 && !legacy && loaded && (
        <div className="policy" style={{ textAlign: "center", padding: "24px 0 0" }}>
          <p><b>No sale is running right now.</b></p>
          <p>New offers are announced here, so check back soon.</p>
          <Link className="btn" to="/shop">Browse all toys</Link>
        </div>
      )}

      {popular.length > 0 && (
        <>
          <h2 style={{ marginTop: 40 }}>Popular right now</h2>
          <div className="grid">{popular.map((t) => <ToyCard key={t.id} toy={t} hot />)}</div>
        </>
      )}
    </section>
  );
}
