/** Gold stars for a rating from 0 to 5 (halves and fractions are filled in proportionally). */
export default function Stars({ value = 0, size = 16 }) {
  const pct = Math.max(0, Math.min(5, Number(value) || 0)) * 20;
  return (
    <span className="stars" style={{ fontSize: size }} role="img" aria-label={`${Number(value).toFixed(1)} out of 5 stars`}>
      <span className="stars-bg">★★★★★</span>
      <span className="stars-fg" style={{ width: pct + "%" }}>★★★★★</span>
    </span>
  );
}
