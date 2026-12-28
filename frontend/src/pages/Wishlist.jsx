import { Link } from "react-router-dom";
import { useStore } from "../context/store.jsx";
import ToyCard from "../components/ToyCard.jsx";

export default function Wishlist() {
  const { toys, wish } = useStore();
  const W = toys.filter((t) => wish.includes(t.id));
  return (
    <section>
      <h2 className="plain" style={{ textAlign: "left" }}>My Wishlist</h2>
      <div className="grid">
        {W.length === 0
          ? <div className="empty"><p style={{ fontSize: "1.2rem" }}>Your wishlist is empty.</p><p>Tap the ♥ on any toy to save it here.</p><Link className="btn" to="/shop">Return to shop</Link></div>
          : W.map((t) => <ToyCard key={t.id} toy={t} />)}
      </div>
    </section>
  );
}
