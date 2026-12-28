# ZuzuKidsClub – what changed in this update

## Dashboard
- Sales chart (7 / 30 / 90 days), orders, average order, toys sold
- "To do" cards: orders to ship, payments pending, new enquiries, low / out of stock (click to open that tab)
- Best sellers, top categories, COD vs online mix
- Profit report: sales - discounts - toy cost = gross profit, then your courier, marketing and other costs = net profit
- Product form: photo upload (many at once, reorder), video upload, cost price (never sent to customers)
- Orders: status filter, 25 per page, detail window, tracking number, print invoice

## Banners & homepage
- Upload banner photo/video and reel video (no more pasting links), live preview
- Separate phone photo, show-from / hide-after dates, move up / down
- Offer countdown is now real: set title + end time in admin (Content > Banners). No offer = hidden

## Security / fixes
- Login tokens expire (customers 30 days, admin 12 hours); expired admin session returns to login
- Editing a product no longer wipes its video; enquiry status values now match the backend
- Per-page browser titles, /sitemap.xml, robots.txt (replace YOUR-DOMAIN in frontend/public/robots.txt)

## Not done yet (needs your decision / bigger work)
Coupons, product reviews, multi-seller marketplace, replacing Pexels demo photos, real shop address / GSTIN
(set them via environment variables, see .env.example), splitting Admin.jsx fully into small files.

## Before you run
Existing database: new columns are added automatically (DDL_AUTO=update). Everyone with an old login is kept
signed in; their 30-day clock starts on first use. Then: cd frontend && npm install && npm run deploy

## Dec 2026 – cart, stock, colours, reviews, readability
- Cart badge hidden when the bag is empty (no more "0").
- Quantity can never go above real stock (and still max 3 per toy): product page, cards, drawer, bag page, checkout suggestions. The bag is trimmed automatically if stock drops.
- Colour options per toy (Toy.colors): own stock + own photos per colour; customer must pick a colour; order line shows "Toy (Red)". Admin > Products > Edit has a "Colour options" box: `Name | #hex | stock | photo links`.
- R/C Stunt Car gets Blue and Red automatically once (ColorSeeder). Blue keeps today's stock, Red starts at 0: set it in Admin.
- My Orders: each toy links to its page; delivered orders show "Rate & review" which opens the review form.
- Background pattern is lighter and text sections sit on soft white panels.

## Dec 2026 (2) – buyers-only reviews, admin colour editor
- Reviews: only a customer with a DELIVERED order containing the toy can write one (checked on the server, once per toy). Others see "Only customers who bought and received this toy can review it". New endpoint GET /api/toys/{id}/reviews/eligibility.
- Admin > Products > Edit: new "Colour options" editor. Add a colour (swatch, name, stock) and upload its own photos; total stock is the sum of the colours.

## Dec 2026 (3) – Add to bag + Buy now everywhere
- Every toy card (home, shop, offers, wishlist, related) has two buttons: Add to bag and Buy now (Buy now goes straight to the bag/checkout). Product page has both too.
- Toys with colours show tappable colour dots on the card; the photos switch with the colour and the buttons use the selected colour.

## Dec 2026 (4) – menus, scroll, button size
- Add to bag / Buy now: same height and width side by side on every card.
- Clicking a link that only changes the filter (/shop?age=..., footer links) now scrolls to the top.
- Shop / By age drop-down menus close after a click (they stay closed until the mouse leaves the menu bar).
