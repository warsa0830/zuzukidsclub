import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../services/api.js";

export function Forgot() {
  const [v, setV] = useState("");
  const [msg, setMsg] = useState("");
  const [err, setErr] = useState("");
  const submit = async (e) => {
    e.preventDefault(); setErr("");
    try { const d = await api("/api/auth/forgot", { method: "POST", body: { email: v } }); setMsg(d.message); } catch (x) { setErr(x.message); }
  };
  return (
    <section className="authwrap"><div className="authbox">
      <h2 className="plain" style={{ textAlign: "left", fontSize: "1.5rem" }}>Forgot your password?</h2>
      <p>Enter your email or mobile number and we will email you a link to choose a new one.</p>
      {msg ? <p style={{ fontWeight: 600 }}>{msg}</p> : (
        <form onSubmit={submit}>
          <label>Email or mobile number<input value={v} onChange={(e) => setV(e.target.value)} autoComplete="username" required /></label>
          <p><button className="btn">Send reset link</button></p>
        </form>
      )}
      <p style={{ color: "#c0260c", fontWeight: 600 }} role="alert">{err}</p>
      <p><Link to="/login">← Back to login</Link></p>
    </div></section>
  );
}

export function Reset() {
  const [sp] = useSearchParams();
  const [a, setA] = useState("");
  const [b, setB] = useState("");
  const [msg, setMsg] = useState("");
  const [err, setErr] = useState("");
  const submit = async (e) => {
    e.preventDefault(); setErr("");
    if (a !== b) { setErr("The two passwords do not match"); return; }
    try {
      const d = await api("/api/auth/reset", { method: "POST", body: { token: sp.get("token") || "", password: a } });
      localStorage.removeItem("tok"); localStorage.removeItem("usr"); setMsg(d.message);
    } catch (x) { setErr(x.message); }
  };
  return (
    <section className="authwrap"><div className="authbox">
      <h2 className="plain" style={{ textAlign: "left", fontSize: "1.5rem" }}>Choose a new password</h2>
      {msg ? <p style={{ fontWeight: 600 }}>{msg} <Link className="btn" to="/login">Login</Link></p> : (
        <form onSubmit={submit}>
          <label>New password (min 6 characters)<input type="password" value={a} onChange={(e) => setA(e.target.value)} minLength={6} autoComplete="new-password" required /></label>
          <label>Repeat new password<input type="password" value={b} onChange={(e) => setB(e.target.value)} minLength={6} autoComplete="new-password" required /></label>
          <p><button className="btn">Save new password</button></p>
        </form>
      )}
      <p style={{ color: "#c0260c", fontWeight: 600 }} role="alert">{err}</p>
    </div></section>
  );
}
