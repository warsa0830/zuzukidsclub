import { useEffect } from "react";
import { Route, Routes, useLocation } from "react-router-dom";
import Layout from "./components/Layout.jsx";
import Home from "./pages/Home.jsx";
import Shop from "./pages/Shop.jsx";
import ToyDetail from "./pages/ToyDetail.jsx";
import Bag from "./pages/Bag.jsx";
import Login from "./pages/Login.jsx";
import { Forgot, Reset } from "./pages/Forgot.jsx";
import Orders from "./pages/Orders.jsx";
import Wishlist from "./pages/Wishlist.jsx";
import Enquiry from "./pages/Enquiry.jsx";
import { About, Privacy, Terms, Returns, Shipping, Cancellation, OldCancelReturn, NotFound } from "./pages/Pages.jsx";
import Offers from "./pages/Offers.jsx";
import Admin from "./pages/Admin.jsx";
import AdminLogin from "./pages/AdminLogin.jsx";

const TITLES = { "/": "ZuzuKidsClub – Toys for every age", "/shop": "Shop toys by age and category", "/bag": "Your bag", "/login": "Log in", "/orders": "My orders", "/wishlist": "My wishlist", "/contact": "Contact us", "/bulk-enquiry": "Bulk toy enquiry", "/about": "About us", "/privacy-policy": "Privacy policy", "/terms": "Terms and conditions", "/shipping-policy": "Shipping and delivery", "/returns-refunds": "Returns and refunds", "/cancellation-policy": "Order cancellation", "/offers": "Offers", "/admin": "Admin", "/admin-login": "Admin login" };

/** Gives every page its own browser title (toy pages set their own). */
function PageTitle() {
  const { pathname } = useLocation();
  useEffect(() => {
    if (pathname.startsWith("/toy/")) return;
    const t = TITLES[pathname];
    document.title = t ? (pathname === "/" ? t : t + " – ZuzuKidsClub") : "ZuzuKidsClub";
  }, [pathname]);
  return null;
}

export default function App() {
  return (
    <>
    <PageTitle />
    <Routes>
      <Route path="admin" element={<Admin />} />
      <Route path="admin-login" element={<AdminLogin />} />
      <Route element={<Layout />}>
        <Route index element={<Home />} />
        <Route path="shop" element={<Shop />} />
        <Route path="toy/:id" element={<ToyDetail />} />
        <Route path="bag" element={<Bag />} />
        <Route path="login" element={<Login />} />
        <Route path="forgot" element={<Forgot />} />
        <Route path="reset" element={<Reset />} />
        <Route path="orders" element={<Orders />} />
        <Route path="wishlist" element={<Wishlist />} />
        <Route path="contact" element={<Enquiry type="CONTACT" />} />
        <Route path="bulk-enquiry" element={<Enquiry type="BULK" />} />
        <Route path="about" element={<About />} />
        <Route path="privacy-policy" element={<Privacy />} />
        <Route path="terms" element={<Terms />} />
        <Route path="shipping-policy" element={<Shipping />} />
        <Route path="returns-refunds" element={<Returns />} />
        <Route path="cancellation-policy" element={<Cancellation />} />
        <Route path="cancellation-return" element={<OldCancelReturn />} />
        <Route path="offers" element={<Offers />} />
        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
    </>
  );
}
