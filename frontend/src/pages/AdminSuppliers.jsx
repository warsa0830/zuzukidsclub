import React,{useEffect,useState} from 'react';
const F=[['name','Name',120],['phone','Phone',15],['gstin','GSTIN',15],['address','Address',200]];
export default function AdminSuppliers({call,setErr}){
 const [list,setList]=useState([]);
 const load=()=>call('/suppliers').then(setList).catch(e=>setErr(e.message));
 useEffect(()=>{load()},[]);
 async function add(e){e.preventDefault();const form=e.currentTarget;try{await call('/suppliers',{method:'POST',body:JSON.stringify(Object.fromEntries(new FormData(form)))});form.reset();load()}catch(x){setErr(x.message)}}
 async function remove(s){if(!window.confirm('Delete '+s.name+'?'))return;try{await call('/suppliers/'+s.id,{method:'DELETE'});load()}catch(x){setErr(x.message)}}
 return <><form className="sup-form" onSubmit={add}>{F.map(([k,l,m])=><input key={k} name={k} placeholder={l} aria-label={l} maxLength={m} required={k==='name'}/>)}<button className="ghost-btn">Add supplier</button></form>
 <div className="adm-table-wrap"><table className="adm-table"><thead><tr>{F.map(f=><th key={f[0]}>{f[1]}</th>)}<th/></tr></thead><tbody>
 {list.map(s=><tr key={s.id}>{F.map(([k])=><td key={k}>{s[k]||'—'}</td>)}<td><button className="text-action" onClick={()=>remove(s)}>Delete</button></td></tr>)}
 {!list.length&&<tr><td colSpan={5}>No suppliers yet. Add your first one above.</td></tr>}</tbody></table></div></>;
}
