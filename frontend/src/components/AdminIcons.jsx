import React from "react";

// simple line icons for the admin menu (24x24, drawn with the current text colour)
const P = {
  Overview: "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
  Products: "M21 8l-9-5-9 5v8l9 5 9-5V8z M3 8l9 5 9-5 M12 13v9",
  Inventory: "M12 2L2 7l10 5 10-5-10-5z M2 17l10 5 10-5 M2 12l10 5 10-5",
  Orders: "M1 1h4l2.7 13.4a2 2 0 002 1.6h9.7a2 2 0 002-1.6L23 6H6 M9 20.5a1 1 0 100 .01 M20 20.5a1 1 0 100 .01",
  Purchases: "M6 2h12v20l-3-2-3 2-3-2-3 2z M9 8h6 M9 12h6",
  "Stores & transfers": "M7 7h13l-4-4 M17 17H4l4 4",
  Reports: "M4 20V10 M12 20V4 M20 20v-7",
  "Tax & banks": "M3 21h18 M5 21V10 M12 21V10 M19 21V10 M2 10l10-7 10 7z",
  Suppliers: "M3 21V7l9-4 9 4v14 M9 21v-6h6v6",
  Returns: "M9 14L4 9l5-5 M4 9h10.5a5.5 5.5 0 010 11H11",
  Profit: "M3 17l6-6 4 4 8-8 M15 7h6v6",
  Coupons: "M20.6 13.4l-7.2 7.2a2 2 0 01-2.8 0L3 13V3h10l7.6 7.6a2 2 0 010 2.8z M7.5 7.5h.01",
  Offers: "M13 2L3 14h9l-1 8 10-12h-9l1-8z",
  Categories: "M4 6h16 M4 12h16 M4 18h16",
  Customers: "M17 21v-2a4 4 0 00-4-4H5a4 4 0 00-4 4v2 M9 11a4 4 0 100-8 4 4 0 000 8 M23 21v-2a4 4 0 00-3-3.9 M16 3.1a4 4 0 010 7.8",
  Enquiries: "M3 5h18v14H3z M3 5l9 8 9-8",
  Reviews: "M12 2l3.1 6.3 6.9 1-5 4.9 1.2 6.8L12 17.8 5.8 21l1.2-6.8-5-4.9 6.9-1z",
  Content: "M3 3h18v18H3z M8.5 10a1.5 1.5 0 100-3 1.5 1.5 0 000 3 M21 15l-5-5L5 21",
  Settings: "M4 21v-7 M4 10V3 M12 21v-9 M12 8V3 M20 21v-5 M20 12V3 M1 14h6 M9 8h6 M17 16h6",
  Logout: "M9 21H5a2 2 0 01-2-2V5a2 2 0 012-2h4 M16 17l5-5-5-5 M21 12H9",
};

export function AdminIcon({ name }) {
  return (
    <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={P[name] || P.Overview} />
    </svg>
  );
}

// the menu, grouped: what the owner uses every day first
export const NAV_GROUPS = [
  { label: "", items: ["Overview"] },
  { label: "Sell", items: ["Orders", "Returns", "Coupons", "Offers"] },
  { label: "Catalog", items: ["Products", "Categories", "Inventory", "Purchases", "Suppliers"] },
  { label: "Network", items: ["Stores & transfers"] },
  { label: "Customers", items: ["Customers", "Enquiries", "Reviews"] },
  { label: "Finance", items: ["Reports", "Profit", "Tax & banks"] },
  { label: "Your store", items: ["Content", "Settings"] },
];

// page title and the one line under it
export const TAB_INFO = {
  Purchases: ["Purchases", "Stock you bought. Saving one adds it to inventory."],
  "Stores & transfers": ["Stores & transfers", "Move stock from the main inventory to a store."],
  Reports: ["Reports", "Paid, shipped and delivered orders."],
  "Tax & banks": ["Tax & banks", "GST summary and your bank accounts."],
  Suppliers: ["Suppliers", "The people you buy toys from."],
  Overview: ["Dashboard", "Track your stock, manage orders, and keep your store running smoothly."],
  Products: ["Products", "Add toys, change prices and photos, and choose what shows in the shop."],
  Inventory: ["Inventory", "How many of each toy you have, and what needs restocking."],
  Orders: ["Orders", "Pack, ship and track every customer order."],
  Returns: ["Returns", "Replacement and return requests from customers."],
  Profit: ["Profit", "What you earned after costs, discounts and delivery."],
  Coupons: ["Coupons", "Discount codes for new customers or chosen toys."],
  Offers: ["Offers", "Timed sales that show on the Offers page with a countdown."],
  Categories: ["Categories", "How toys are grouped in the shop."],
  Customers: ["Customers", "People who have registered on your store."],
  Reviews: ["Reviews", "Customer reviews show in the shop straight away. Hide or delete any you do not want."],
  Enquiries: ["Enquiries", "Messages and bulk enquiries from visitors."],
  Content: ["Content", "Home page banners, reels and the offer countdown."],
  Settings: ["Settings", "Discounts, delivery, cash on delivery and replacement."],
};
