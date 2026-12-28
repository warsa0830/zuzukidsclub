import React from 'react';
const TABS=[['ALL','All'],['PLACED','Placed'],['PAYMENT_PENDING','Payment pending'],['PAID','Paid'],['SHIPPED','Shipped'],['DELIVERED','Delivered'],['CANCELLED','Cancelled'],['RETURNED','Returned']];
export default function OrderTabs({orders,value,onChange}){
 return <div className="order-tabs">{TABS.map(([k,l])=><button key={k} type="button" className={value===k?'on':''} onClick={()=>onChange(k)}>{l} <span>{k==='ALL'?orders.length:orders.filter(o=>o.status===k).length}</span></button>)}</div>;
}
