import { useEffect, useState } from "react";
import { Link, Navigate, useSearchParams } from "react-router-dom";
import { api } from "../services/api.js";
import { useStore } from "../context/store.jsx";

export default function Login() {
  const { user, saveSession } = useStore();
  const [sp] = useSearchParams();
  const [tab, setTab] = useState(["reg", "admin"].includes(sp.get("tab")) ? sp.get("tab") : "login");
  const [adminReq, setAdminReq] = useState(sp.get("req") === "1");
  const [err, setErr] = useState("");
  const [msg, setMsg] = useState("");
  const [f, setF] = useState({ login: "", password: "", name: "", email: "", phone: "" });
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const [otpMode, setOtpMode] = useState(false); // login with a mobile OTP instead of a password
  const [otp, setOtp] = useState({ sent: false, code: "", dev: false, devCode: "" });
  const [sending, setSending] = useState(false);
  const [otpErr, setOtpErr] = useState(""); // shown right next to the OTP button so it cannot be missed
  const [cool, setCool] = useState(0); // seconds until "Resend OTP" works
  useEffect(() => { if (cool <= 0) return; const t = setTimeout(() => setCool(cool - 1), 1000); return () => clearTimeout(t); }, [cool]);
  const resetOtp = () => { setOtp({ sent: false, code: "", dev: false, devCode: "" }); setOtpErr(""); };
  const sendOtp = async (purpose) => {
    setErr(""); setMsg(""); setOtpErr("");
    if (!/^[6-9]\d{9}$/.test(f.phone.trim())) { setOtpErr("Enter a valid 10-digit mobile number (starting with 6, 7, 8 or 9)"); return; }
    setSending(true);
    try {
      const d = await api("/api/auth/otp/send", { method: "POST", body: { phone: f.phone.trim(), purpose } });
      setOtp({ sent: true, code: "", dev: !!d.dev, devCode: d.devCode || "" }); setCool(30);
    } catch (x) { setOtpErr(x.message || "The OTP could not be sent. Please try again."); } finally { setSending(false); }
  };
  const otpBox = (purpose) => !otp.sent ? (
    <>
      <p><button type="button" className="btn" disabled={sending} onClick={() => sendOtp(purpose)}>{sending ? "Sending OTP…" : purpose === "login" ? "Send OTP" : "Verify mobile with OTP"}</button></p>
      {otpErr && <p role="alert" style={{ color: "#c0260c", fontWeight: 600, margin: "0 0 8px" }}>{otpErr}</p>}
    </>
  ) : (
    <>
      <label>Enter the 6-digit OTP sent to {f.phone}<input value={otp.code} onChange={(e) => setOtp({ ...otp, code: e.target.value.replace(/\D/g, "") })} inputMode="numeric" maxLength={6} pattern="[0-9]{6}" autoComplete="one-time-code" required /></label>
      {otp.dev && <p className="note2" style={{ marginTop: 0 }}>{otp.devCode ? <>SMS is not set up on this computer. Test code: <b>{otp.devCode}</b></> : "SMS is not set up yet, so the code is printed in the backend console."}</p>}
      {otpErr && <p role="alert" style={{ color: "#c0260c", fontWeight: 600, margin: "0 0 8px" }}>{otpErr}</p>}
      <p style={{ margin: "0 0 8px" }}><button type="button" className="ghost-btn" disabled={cool > 0 || sending} onClick={() => sendOtp(purpose)}>{cool > 0 ? "Resend OTP in " + cool + "s" : "Resend OTP"}</button></p>
    </>
  );

  if (user) return <Navigate to={"/"} replace />;

  const go = async (e, url, body, after) => {
    e.preventDefault(); setErr(""); setMsg("");
    try { const d = await api(url, { method: "POST", body }); after(d); } catch (x) { setErr(x.message); }
  };
  const session = (d) => { saveSession(d); if (d.user.role === "ADMIN") window.location.href = "/admin"; };

  return (
    <section className="authwrap"><div className="authbox">
      <div className="tabs">
        {[["login", "Login"], ["reg", "Register"], ["admin", "Admin"]].map(([k, l]) => <button key={k} className="tab" aria-pressed={tab === k} onClick={() => { setTab(k); setErr(""); setMsg(""); resetOtp(); }}>{l}</button>)}
      </div>

      {tab === "login" && !otpMode && (
        <form onSubmit={(e) => go(e, "/api/auth/login", { login: f.login, password: f.password }, session)}>
          <label>Email or mobile number<input value={f.login} onChange={set("login")} autoComplete="username" required /></label>
          <label>Password<input type="password" value={f.password} onChange={set("password")} autoComplete="current-password" required /></label>
          <p><button className="btn">Login</button></p>
          <p style={{ margin: 0 }}><a href="#" onClick={(e) => { e.preventDefault(); setOtpMode(true); setErr(""); resetOtp(); }}>Login with a mobile OTP instead</a></p>
        </form>
      )}
      {tab === "login" && otpMode && (
        <form onSubmit={(e) => go(e, "/api/auth/otp/login", { phone: f.phone.trim(), code: otp.code }, session)}>
          <label>Mobile number<input value={f.phone} onChange={(e) => { setF({ ...f, phone: e.target.value }); resetOtp(); }} inputMode="numeric" maxLength={10} pattern="[6-9][0-9]{9}" autoComplete="tel-national" required /></label>
          {otpBox("login")}
          {otp.sent && <p><button className="btn">Verify &amp; Login</button></p>}
          <p style={{ margin: 0 }}><a href="#" onClick={(e) => { e.preventDefault(); setOtpMode(false); setErr(""); resetOtp(); }}>Use password instead</a></p>
        </form>
      )}
      {tab === "reg" && (
        <form onSubmit={(e) => {
          if (!otp.sent || otp.code.length !== 6) { e.preventDefault(); setErr("Verify your mobile number with the OTP first"); return; }
          go(e, "/api/auth/register", { name: f.name, email: f.email, phone: f.phone.trim(), password: f.password, otp: otp.code }, session);
        }}>
          <label>Full name<input value={f.name} onChange={set("name")} autoComplete="name" required /></label>
          <label>Email<input type="email" value={f.email} onChange={set("email")} autoComplete="email" required /></label>
          <label>Mobile number (10 digits, you can log in with it)<input value={f.phone} onChange={(e) => { setF({ ...f, phone: e.target.value }); resetOtp(); }} inputMode="numeric" maxLength={10} pattern="[6-9][0-9]{9}" autoComplete="tel-national" required /></label>
          {otpBox("register")}
          <label>Password (min 6 characters)<input type="password" value={f.password} onChange={set("password")} minLength={6} autoComplete="new-password" required /></label>
          <p><button className="btn">Create account</button></p>
        </form>
      )}
      {tab === "admin" && !adminReq && (
        <form onSubmit={(e) => go(e, "/api/auth/admin-login", { email: f.email, password: f.password }, (d) => { saveSession(d); window.location.href = "/admin"; })}>
          <p className="note2" style={{ marginTop: 0 }}>For shop staff only. You will go to the admin panel.</p>
          <label>Admin email<input type="email" value={f.email} onChange={set("email")} autoComplete="username" required /></label>
          <label>Password<input type="password" value={f.password} onChange={set("password")} autoComplete="current-password" required /></label>
          <p><button className="btn">Sign in as admin</button></p>
          <p style={{ margin: 0 }}><a href="#" onClick={(e) => { e.preventDefault(); setAdminReq(true); setErr(""); }}>New staff member? Request admin access</a></p>
        </form>
      )}
      {tab === "admin" && adminReq && (msg ? <p style={{ color: "#1b8a5a", fontWeight: 600 }}>{msg}</p> : (
        <form onSubmit={(e) => go(e, "/api/auth/admin-register", { name: f.name, email: f.email, phone: f.phone, password: f.password }, (d) => setMsg(d.message))}>
          <p className="note2" style={{ marginTop: 0 }}>An existing admin must verify and approve you before you can sign in as admin.</p>
          <label>Full name<input value={f.name} onChange={set("name")} required /></label>
          <label>Email<input type="email" value={f.email} onChange={set("email")} required /></label>
          <label>Mobile (optional)<input value={f.phone} onChange={set("phone")} inputMode="numeric" maxLength={10} /></label>
          <label>Password (min 8 characters)<input type="password" value={f.password} onChange={set("password")} minLength={8} autoComplete="new-password" required /></label>
          <p><button className="btn">Request admin access</button></p>
          <p style={{ margin: 0 }}><a href="#" onClick={(e) => { e.preventDefault(); setAdminReq(false); setErr(""); }}>← Back to admin sign in</a></p>
        </form>
      ))}
      <p style={{ color: "#c0260c", fontWeight: 600 }} role="alert">{err}</p>
      {tab !== "reg" && <p><Link to="/forgot">Forgot password?</Link></p>}
      <p className="note2">You stay logged in on this device until you log out.</p>
    </div></section>
  );
}
