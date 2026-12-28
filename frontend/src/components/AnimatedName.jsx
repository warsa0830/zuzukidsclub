// The ZuzuKidsClub name, one coloured letter at a time, gently bouncing in a wave.
// Colours follow the logo: Zuzu = yellow/blue, Kids = red, Club = green.
const PARTS = [
  { text: "Zuzu", colors: ["#f5b50a", "#2f8fe0", "#f5b50a", "#2f8fe0"] },
  { text: "Kids", colors: ["#e8332f"] },
  { text: "Club", colors: ["#2fae4a"] },
];

export default function AnimatedName() {
  let i = 0;
  return (
    <span className="zname" aria-label="ZuzuKidsClub">
      {PARTS.flatMap((p) =>
        [...p.text].map((ch, k) => {
          const n = i++;
          return (
            <span key={n} aria-hidden="true" style={{ "--c": p.colors[k % p.colors.length], "--i": n }}>
              {ch}
            </span>
          );
        })
      )}
    </span>
  );
}
