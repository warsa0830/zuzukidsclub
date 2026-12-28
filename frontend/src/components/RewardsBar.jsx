import { inr } from "../services/api.js";
import { useStore } from "../context/store.jsx";

/** "Add more, save more" progress bar shown in the bag drawer and on the checkout page. */
export default function RewardsBar({ subtotal }) {
  const { settings } = useStore();
  const tiers = [{ at: settings.freeDeliveryAbove, label: "Free delivery" }];
  if (settings.discountPercent > 0) tiers.push({ at: settings.discountAbove, label: `Extra ${settings.discountPercent}% off` });
  tiers.sort((a, b) => a.at - b.at);
  const max = tiers[tiers.length - 1].at;
  const pct = Math.min(100, (subtotal / max) * 100);
  const next = tiers.find((t) => subtotal < t.at);
  return (
    <div className="rewards">
      <p className={"rw-title" + (next ? "" : " ok")}>
        {next ? <>Add <b>{inr(next.at - subtotal)}</b> more to unlock <b>{next.label}</b></> : <>🎉 All rewards unlocked!</>}
      </p>
      <div className="rw-track">
        <div className="rw-fill" style={{ width: pct + "%" }} />
        {tiers.map((t) => (
          <span key={t.at} className={"rw-dot" + (subtotal >= t.at ? " on" : "")} style={{ left: (t.at / max) * 100 + "%" }}>{subtotal >= t.at ? "✓" : ""}</span>
        ))}
      </div>
      <div className="rw-labels">
        {tiers.map((t) => (
          <span key={t.at} style={{ left: (t.at / max) * 100 + "%" }} className={subtotal >= t.at ? "on" : ""}><b>{inr(t.at)}</b><br />{t.label}</span>
        ))}
      </div>
    </div>
  );
}
