import React,{useEffect,useState} from 'react';
import {inr} from '../services/api.js';
import {downloadXlsx} from '../utils/xlsx.js';

function useList(path,call,setErr){
 const [list,set]=useState([]);
 const load=()=>call(path).then(set).catch(e=>setErr(e.message));
 useEffect(()=>{load()},[path]);
 async function add(e){e.preventDefault();const f=e.currentTarget;try{await call(path,{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(f)))});f.reset();load()}catch(x){setErr(x.message)}}
 return [list,add];
}
const Table=({head,rows})=><div className="adm-table-wrap"><table className="adm-table"><thead><tr>{head.map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>{rows.map((r,i)=><tr key={i}>{r.map((c,j)=><td key={j}>{c}</td>)}</tr>)}{!rows.length&&<tr><td colSpan={head.length}>Nothing here yet.</td></tr>}</tbody></table></div>;
const In=({name,label,...p})=><input name={name} placeholder={label} aria-label={label} required {...p}/>;
const Pick=({name,label,items})=><select name={name} aria-label={label} required defaultValue=""><option value="" disabled>{label}</option>{items.map(x=><option key={x.id} value={x.id}>{x.name}</option>)}</select>;
const day=d=>new Date(d).toLocaleDateString('en-IN');

export function Purchases({call,setErr,toys}){
 const [list,add]=useList('/purchases',call,setErr),[sup]=useList('/suppliers',call,setErr);
 return <><form className="sup-form" onSubmit={add}><Pick name="supplierId" label="Supplier" items={sup}/><Pick name="toyId" label="Product" items={toys}/><In name="color" label="Colour (if any)" required={false}/><In name="qty" label="Quantity" type="number" min="1"/><In name="unitCost" label="Cost per piece (₹)" type="number" min="0"/><button className="ghost-btn">Add purchase</button></form>
 <Table head={['Date','Supplier','Product','Qty','Total']} rows={[...list].reverse().map(p=>[day(p.createdAt),p.supplier,p.toy+(p.color?' ('+p.color+')':''),p.qty,inr(p.qty*p.unitCost)])}/></>;
}
export function Transfers({call,setErr,toys}){
 const [list,add]=useList('/transfers',call,setErr),held={};
 list.forEach(t=>{const k=[t.store.toLowerCase(),t.toyId,(t.color||'').toLowerCase()].join('|');held[k]={...t,qty:(held[k]?.qty||0)+t.qty}});
 return <><form className="sup-form" onSubmit={add}><In name="store" label="Store name"/><Pick name="toyId" label="Product" items={toys}/><In name="color" label="Colour (if any)" required={false}/><In name="qty" label="Qty (minus to return)" type="number"/><button className="ghost-btn">Transfer stock</button></form>
 <h3>Sent to stores</h3><Table head={['Store','Product','Qty']} rows={Object.values(held).filter(h=>h.qty).map(h=>[h.store,h.toy+(h.color?' ('+h.color+')':''),h.qty])}/>
 <h3>History</h3><Table head={['Date','Store','Product','Qty']} rows={[...list].reverse().map(t=>[day(t.createdAt),t.store,t.toy,t.qty])}/></>;
}
const sold=orders=>orders.filter(o=>['PAID','SHIPPED','DELIVERED'].includes(o.status));
const month=o=>new Date(o.createdAt).toLocaleDateString('en-IN',{month:'short',year:'numeric'});
function group(rows,key){const m={};rows.forEach(r=>{const k=key(r),g=m[k]||(m[k]=[k,0,0]);g[1]+=r.a;g[2]+=r.b});return Object.values(m)}
const Export=({name,head,rows})=><button type="button" className="ghost-btn" onClick={()=>downloadXlsx(name+'.xlsx',[{name,cols:head.map(h=>({h,w:18})),rows}])}>Export Excel</button>;
function Block({title,name,head,rows}){return <><div className="sup-form"><h3>{title}</h3><Export name={name} head={head} rows={rows}/></div><Table head={head} rows={rows}/></>}

export function Reports({orders}){
 const s=sold(orders);
 return <><Block title="Sales by month (₹)" name="monthly-sales" head={['Month','Orders','Sales']} rows={group(s.map(o=>({o,a:1,b:Number(o.total||0)})),r=>month(r.o))}/>
 <Block title="Sales by channel (₹)" name="channel-sales" head={['Channel','Orders','Sales']} rows={group(s.map(o=>({o,a:1,b:Number(o.total||0)})),r=>r.o.channel==='STORE'?'Store':'Online')}/>
 <Block title="Product sales, before discounts (₹)" name="product-sales" head={['Product','Pieces','Sales']} rows={group(s.flatMap(o=>(o.items||[]).map(i=>({n:i.name,a:i.qty,b:i.price*i.qty}))),r=>r.n).sort((x,y)=>y[2]-x[2])}/></>;
}
export function TaxBanks({orders,call,setErr}){
 const [banks,add]=useList('/banks',call,setErr);
 const lines=sold(orders).flatMap(o=>{const f=o.subtotal>0?(o.subtotal-(o.discount||0))/o.subtotal:1;return(o.items||[]).map(i=>{const t=i.price*i.qty*f,r=i.gstRate||0,a=t*100/(100+r);return{k:month(o)+' · '+r+'%',a,b:t-a}})});
 const gst=group(lines,l=>l.k).map(([k,a,b])=>[k,a.toFixed(2),b.toFixed(2)]);
 return <><Block title="GST on sales (₹)" name="gst-summary" head={['Month and rate','Taxable value','GST']} rows={gst}/>
 <h3>Bank accounts</h3><form className="sup-form" onSubmit={add}><In name="bank" label="Bank"/><In name="holder" label="Account holder"/><In name="accountNo" label="Account number"/><In name="ifsc" label="IFSC"/><button className="ghost-btn">Add account</button></form>
 <Table head={['Bank','Holder','Account','IFSC']} rows={banks.map(b=>[b.bank,b.holder,'••••'+String(b.accountNo||'').slice(-4),b.ifsc])}/></>;
}
