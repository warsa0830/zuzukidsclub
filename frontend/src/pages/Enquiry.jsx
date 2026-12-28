import { useState } from "react";
import { api } from "../services/api.js";

/** The Contact page (type CONTACT) and the Bulk enquiry page (type BULK). Messages appear in the admin Enquiries tab. */
export default function Enquiry({ type }) {
  const bulk = type === "BULK";
  const [f, setF] = useState({ name: "", company: "", phone: "", email: "", message: "" });
  const [msg, setMsg] = useState("");
  const [err, setErr] = useState("");
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const submit = async (e) => {
    e.preventDefault(); setErr("");
    try { const d = await api("/api/enquiries", { method: "POST", body: { ...f, type } }); setMsg(d.message); } catch (x) { setErr(x.message); }
  };
  return (
    <section className="two-col" style={{ paddingTop: 56, alignItems: "start" }}>
      <div>
        <h2 className="plain" style={{ textAlign: "left", marginBottom: 6 }}>{bulk ? "Bulk Enquiry" : "Get in touch"}</h2>
        <span className="script" style={{ textAlign: "left" }}>{bulk ? "schools, gifting and retail" : "we love to hear from you"}</span>
        {bulk
          ? <p>Buying toys for a school, a birthday event, a festival gift or your own shop? Tell us what you need and how many, and we will send you a special quote.</p>
          : <p>📍 ANP ATLANTIS, Pune, Maharashtra<br />✉ warsa0830@gmail.com<br />📞 +91 00000 00000</p>}
      </div>
      <form className="cform" onSubmit={submit}>
        {msg ? <p style={{ fontWeight: 600 }}>🎉 {msg}</p> : (<>
          <label>Your name<input value={f.name} onChange={set("name")} required /></label>
          {bulk && <label>Company / school (optional)<input value={f.company} onChange={set("company")} /></label>}
          <div className="two">
            <label>Mobile<input value={f.phone} onChange={set("phone")} inputMode="numeric" maxLength={10} /></label>
            <label>Email<input type="email" value={f.email} onChange={set("email")} /></label>
          </div>
          <label>{bulk ? "Toys and quantity needed" : "Message"}<input value={f.message} onChange={set("message")} placeholder={bulk ? "e.g. 50 puzzle sets and 30 soft toys" : ""} required /></label>
          <p role="alert" style={{ color: "#c0260c", fontWeight: 600 }}>{err}</p>
          <p><button className="btn">{bulk ? "Send enquiry" : "Send message"}</button></p>
        </>)}
      </form>
    </section>
  );
}
