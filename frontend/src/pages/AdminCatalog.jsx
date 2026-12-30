import { AGES } from "../utils/util.jsx";
import React, { useEffect, useState } from "react";
import { UploadButton, SizeNote } from "../components/AdminParts.jsx";
import { api } from "../services/api.js";

export default function AdminCatalog({ mode, data, call, load, setErr }) {
  const [name, setName] = useState("");
  const [allImg, setAllImg] = useState("");
  useEffect(() => { api("/api/categories/shop-all-image").then(d=>setAllImg(d.image)).catch(()=>{}); }, []);
  const [parentId, setParentId] = useState("");
  const [banner, setBanner] = useState({ title:"", subtitle:"", buttonText:"Shop now", linkUrl:"/shop", mediaType:"IMAGE", mediaUrl:"", layout:"SPLIT", active:true, mobileUrl:"", startDate:"", endDate:"", placement:"" });
  const [editing, setEditing] = useState(null);
  const [reel, setReel] = useState({title:"",videoUrl:"",toyId:""});
  const [busy, setBusy] = useState(false);
  const run = async fn => { setBusy(true); setErr(""); try { await fn(); await load(); } catch(e) { setErr(e.message || "Action failed"); } finally { setBusy(false); } };
  if (mode === "categories") {
    const setAllPhoto = image => run(async()=>{ await call("/categories/shop-all-image",{method:"PUT",body:JSON.stringify({image})}); setAllImg(image); });
    const setPhoto = (c,image) => run(()=>call("/categories/"+c.id+"/image",{method:"PUT",body:JSON.stringify({image})}));
    const create = e => { e.preventDefault(); run(async()=>{ await call("/categories",{method:"POST",body:JSON.stringify({name,parentId:parentId?Number(parentId):null})}); setName(""); setParentId(""); }); };
    const rename = c => { const next=window.prompt("New category name",c.name); if(next && next.trim()!==c.name) run(()=>call("/categories/"+c.id,{method:"PUT",body:JSON.stringify({name:next.trim()})})); };
    const remove = c => { if(window.confirm(`Delete “${c.name}”? This is only possible when no products or sub-categories use it.`)) run(()=>call("/categories/"+c.id,{method:"DELETE"})); };
    return <div className="catalog-layout">
      <section className="adm-card"><div className="card-heading"><div><h3>Category management</h3><p>Create and organize storefront categories</p></div></div>
        <form className="catalog-form" onSubmit={create}>
          <label>Category name<input value={name} onChange={e=>setName(e.target.value)} minLength="2" maxLength="40" required placeholder="e.g. Educational Toys"/></label>
          <label>Parent category<select value={parentId} onChange={e=>setParentId(e.target.value)}><option value="">Main category</option>{data.categories.map(c=><option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
          <button className="primary-btn" disabled={busy}>＋ Add category</button>
        </form>
      </section>
      <section className="adm-card"><h3>Store categories</h3><p className="muted">Renaming a category also updates products linked to it.</p>
        {!data.categories.length && <p className="adm-empty">No categories configured.</p>}
        <div className="catalog-row"><div><b>Shop all</b><small>Home page card that opens every toy</small></div>{allImg && <img src={allImg} alt="" style={{width:64,height:48,objectFit:"cover",borderRadius:7}}/>}<UploadButton label={allImg?"Change photo":"⬆ Add photo"} onDone={setAllPhoto} onError={setErr}/>{allImg && <button className="text-action" onClick={()=>setAllPhoto("")}>Remove photo</button>}</div>
        {data.categories.map(c=><div className="catalog-row" key={c.id}><div><b>{c.name}</b><small>Main category · {(c.children||[]).length} sub-categories</small></div>{c.image && <img src={c.image} alt="" style={{width:64,height:48,objectFit:"cover",borderRadius:7}}/>}<small>Required: 800 × 800 px</small><UploadButton label={c.image?"Change photo":"⬆ Add photo"} onDone={u=>setPhoto(c,u)} onError={setErr}/>{c.image && <button className="text-action" onClick={()=>setPhoto(c,"")}>Remove photo</button>}<button className="text-action" onClick={()=>rename(c)}>Rename</button><button className="danger-action" onClick={()=>remove(c)}>Delete</button>
          {(c.children||[]).map(k=><div className="catalog-child" key={k.id}><span>↳ {k.name}</span><button className="text-action" onClick={()=>rename(k)}>Rename</button><button className="danger-action" onClick={()=>remove(k)}>Delete</button></div>)}
        </div>)}
      </section>
    </div>;
  }
  const saveBanner = e => { e.preventDefault(); run(async()=>{ const payload={...banner}; await call(editing?"/banners/"+editing:"/banners",{method:editing?"PUT":"POST",body:JSON.stringify(payload)}); setEditing(null); setBanner({title:"",subtitle:"",buttonText:"Shop now",linkUrl:"/shop",mediaType:"IMAGE",mediaUrl:"",layout:"SPLIT",active:true,mobileUrl:"",startDate:"",endDate:"", placement:""}); }); };
  const editBanner = b => { setEditing(b.id); setBanner({title:b.title||"",subtitle:b.subtitle||"",buttonText:b.buttonText||"Shop now",linkUrl:b.linkUrl||"/shop",mediaType:b.mediaType||"IMAGE",mediaUrl:b.mediaUrl||"",layout:b.layout||"SPLIT",active:b.active!==false,mobileUrl:b.mobileUrl||"",startDate:b.startDate||"",endDate:b.endDate||"", placement:b.placement||""}); window.scrollTo({top:0,behavior:"smooth"}); };
  const toggleBanner = b => run(()=>call(`/banners/${b.id}/active`,{method:"PUT",body:JSON.stringify({active:!b.active})}));
  const deleteBanner = b => { if(window.confirm(`Delete banner “${b.title}”?`)) run(()=>call(`/banners/${b.id}`,{method:"DELETE"})); };
  return <div className="catalog-layout">
    <OfferPanel call={call} setErr={setErr}/>
    <section className="adm-card"><div className="card-heading"><div><h3>{editing?"Edit homepage banner":"Add homepage banner"}</h3><p>Changes appear in the storefront hero carousel</p></div></div>
      <form className="catalog-form banner-form" onSubmit={saveBanner}>
        <label>Title<input required minLength="2" maxLength="80" value={banner.title} onChange={e=>setBanner({...banner,title:e.target.value})}/></label>
        <label>Subtitle<input maxLength="120" value={banner.subtitle} onChange={e=>setBanner({...banner,subtitle:e.target.value})}/></label>
        <label>Button text<input value={banner.buttonText} onChange={e=>setBanner({...banner,buttonText:e.target.value})}/></label>
        <label>Destination URL<input value={banner.linkUrl} onChange={e=>setBanner({...banner,linkUrl:e.target.value})} placeholder="/shop or https://…"/></label>
        <label>Where to show<select value={banner.placement||""} onChange={e=>setBanner({...banner,placement:e.target.value})}><option value="">Top slider</option><optgroup label="Banner only, as many as you like">{["Shop by price","Shop by category","Shop by age","Picture boxes","Reels and offer"].map(n=><option key={n} value={"Above: "+n}>Above {n==="Picture boxes"?"Find the perfect toy":n}</option>)}</optgroup><option value="Section">Middle of page: banner with 6 tiles</option><optgroup label="Shop by price photo">{[499,699,999,1499].map(n=><option key={n} value={"Price: "+n}>Price: under ₹{n+1}</option>)}</optgroup><optgroup label="Shop by age photo">{AGES.slice(1).map(g=><option key={g[0]} value={"Age: "+g[0]}>Age: {g[0]}</option>)}</optgroup></select></label>
        {(()=>{const p=banner.placement||"";const [w,h,what]=p.startsWith("Box: ")?[800,800,"Picture box photo"]:p.startsWith("Price: ")?[800,800,"Price tile photo"]:p.startsWith("Age: ")?[400,400,"Age photo (shown as a circle)"]:p==="Section"||p.startsWith("Above: ")?[1600,400,"Middle banner"]:[1600,600,"Banner"];return <><SizeNote w={w} h={h} what={what} url={banner.mediaType==="VIDEO"?"":banner.mediaUrl}/>{!p&&<SizeNote w={800} h={800} what="Phone photo (optional)" url={banner.mobileUrl}/>}</>})()}
        <label>Media type<select value={banner.mediaType} onChange={e=>setBanner({...banner,mediaType:e.target.value,layout:e.target.value==="VIDEO"?"FULL":banner.layout})}><option>IMAGE</option><option>VIDEO</option></select></label>
        <label>Layout<select value={banner.layout} onChange={e=>setBanner({...banner,layout:e.target.value})}><option value="SPLIT">Split</option><option value="FULL">Full width</option></select></label>
        <label className="catalog-wide">Image/video<span className="catalog-actions"><input required value={banner.mediaUrl} onChange={e=>setBanner({...banner,mediaUrl:e.target.value})} placeholder="Upload a file, or paste /uploads/… or https://…"/><UploadButton accept={banner.mediaType==="VIDEO"?"video/mp4,video/webm":"image/*"} label="⬆ Upload" onDone={u=>setBanner(b=>({...b,mediaUrl:u}))} onError={setErr}/></span></label>
        <label className="catalog-wide">Phone photo (optional, shown on small screens)<span className="catalog-actions"><input value={banner.mobileUrl} onChange={e=>setBanner({...banner,mobileUrl:e.target.value})} placeholder="A taller or squarer crop works best on phones"/><UploadButton label="⬆ Upload" onDone={u=>setBanner(b=>({...b,mobileUrl:u}))} onError={setErr}/></span></label>
        <label>Show from (optional)<input type="date" value={banner.startDate} onChange={e=>setBanner({...banner,startDate:e.target.value})}/></label>
        <label>Hide after (optional)<input type="date" value={banner.endDate} min={banner.startDate||undefined} onChange={e=>setBanner({...banner,endDate:e.target.value})}/></label>
        {banner.mediaUrl&&banner.mediaType!=="VIDEO"&&<div className="catalog-wide"><small className="muted">Preview</small><img className="banner-preview" src={banner.mediaUrl} alt=""/></div>}
        <label className="catalog-check"><input type="checkbox" checked={banner.active} onChange={e=>setBanner({...banner,active:e.target.checked})}/> Visible on homepage</label>
        <div className="catalog-actions"><button className="primary-btn" disabled={busy}>{busy?"Saving…":editing?"Save changes":"Create banner"}</button>{editing&&<button type="button" className="secondary-btn" onClick={()=>{setEditing(null);setBanner({title:"",subtitle:"",buttonText:"Shop now",linkUrl:"/shop",mediaType:"IMAGE",mediaUrl:"",layout:"SPLIT",active:true,mobileUrl:"",startDate:"",endDate:"", placement:""});}}>Cancel edit</button>}</div>
      </form>
    </section>
    <section className="adm-card"><h3>Homepage banners ({data.banners.length})</h3>
      {data.banners.map(b=><div className="catalog-row" key={b.id}>{b.mediaType!=="VIDEO"&&<img src={b.mediaUrl} alt="" style={{width:64,height:42,objectFit:"cover",borderRadius:7}}/>}<div><b>{b.title}</b><small>{b.placement||"Top slider"} · {b.mediaType}{b.startDate||b.endDate?` · ${b.startDate||"…"} → ${b.endDate||"…"}`:""}</small></div><button className="text-action" disabled={busy} title="Move earlier" onClick={()=>run(()=>call(`/banners/${b.id}/move`,{method:"PUT",body:JSON.stringify({dir:-1})}))}>↑</button><button className="text-action" disabled={busy} title="Move later" onClick={()=>run(()=>call(`/banners/${b.id}/move`,{method:"PUT",body:JSON.stringify({dir:1})}))}>↓</button><span className={"pill-status "+(b.active?"good":"bad")}>{b.active?"ACTIVE":"HIDDEN"}</span><button className="text-action" onClick={()=>editBanner(b)}>Edit</button><button className="text-action" onClick={()=>toggleBanner(b)}>{b.active?"Hide":"Show"}</button><button className="danger-action" onClick={()=>deleteBanner(b)}>Delete</button></div>)}
      {!data.banners.length&&<p className="adm-empty">No homepage banners yet.</p>}
    </section>
    <section className="adm-card"><h3>Add a toy reel</h3><p className="muted">Use an uploaded video URL (/uploads/…) or a secure https:// video URL.</p>
      <form className="catalog-form" onSubmit={e=>{e.preventDefault();run(async()=>{await call("/reels",{method:"POST",body:JSON.stringify({...reel,toyId:reel.toyId?Number(reel.toyId):null})});setReel({title:"",videoUrl:"",toyId:""});});}}>
        <label>Reel title<input required value={reel.title} onChange={e=>setReel({...reel,title:e.target.value})}/></label>
        <label>Video<span className="catalog-actions"><input required value={reel.videoUrl} onChange={e=>setReel({...reel,videoUrl:e.target.value})} placeholder="Upload an MP4, or paste a https:// link"/><UploadButton accept="video/mp4,video/webm" label="⬆ Upload" onDone={u=>setReel(r=>({...r,videoUrl:u}))} onError={setErr}/></span></label>
        <label>Linked product<select value={reel.toyId} onChange={e=>setReel({...reel,toyId:e.target.value})}><option value="">No linked product</option>{data.toys.map(t=><option key={t.id} value={t.id}>{t.name}</option>)}</select></label>
        <button className="primary-btn" disabled={busy}>＋ Add reel</button>
      </form>
    </section>
    <section className="adm-card"><h3>Toy reels ({data.reels.length})</h3>
      {data.reels.map(r=><div className="catalog-row" key={r.id}><div><b>{r.title}</b><small>{r.videoUrl} {r.toyId?`· Product #${r.toyId}`:""}</small></div><span className={"pill-status "+(r.active?"good":"bad")}>{r.active?"ACTIVE":"HIDDEN"}</span><button className="text-action" onClick={()=>run(()=>call(`/reels/${r.id}/active`,{method:"PUT",body:JSON.stringify({active:!r.active})}))}>{r.active?"Hide":"Show"}</button><button className="danger-action" onClick={()=>{if(window.confirm(`Delete reel “${r.title}”?`))run(()=>call(`/reels/${r.id}`,{method:"DELETE"}));}}>Delete</button></div>)}
      {!data.reels.length&&<p className="adm-empty">No reels configured.</p>}
    </section>
  </div>;
}

/** The countdown offer on the home page. Leave it empty and the countdown is hidden. */
function OfferPanel({ call, setErr }) {
  const [title, setTitle] = useState("");
  const [ends, setEnds] = useState(""); // value of a datetime-local input
  const [msg, setMsg] = useState("");
  const toLocal = iso => { const d = new Date(iso); const p = n => String(n).padStart(2, "0"); return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`; };
  useEffect(() => {
    api("/api/offer").then(o => { setTitle(o.title || ""); setEnds(o.endsAt ? toLocal(o.endsAt) : ""); }).catch(() => {});
  }, []);
  async function save(e) {
    e.preventDefault(); setMsg(""); setErr("");
    try { await call("/offer", { method: "PUT", body: JSON.stringify({ title, endsAt: ends ? new Date(ends).toISOString() : "" }) }); setMsg("Saved. The home page countdown is " + (ends ? "on." : "hidden.")); }
    catch (er) { setErr(er.message); }
  }
  return (
    <section className="adm-card">
      <div className="card-heading"><div><h3>Home page offer countdown</h3><p>Shows a real timer until the end time you choose. Clear the time to hide it.</p></div></div>
      <form className="catalog-form banner-form" onSubmit={save}>
        <label>Offer title<input maxLength="80" value={title} onChange={e => setTitle(e.target.value)} placeholder="e.g. Winter toy sale – up to 30% off"/></label>
        <label>Ends on<input type="datetime-local" value={ends} onChange={e => setEnds(e.target.value)}/></label>
        <div className="catalog-actions"><button className="primary-btn">Save offer</button><button type="button" className="secondary-btn" onClick={() => setEnds("")}>Clear time</button>{msg && <small className="muted">{msg}</small>}</div>
      </form>
    </section>
  );
}
