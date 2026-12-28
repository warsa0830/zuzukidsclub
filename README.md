# ZuzuKidsClub: React + Spring Boot

    toys-react-springboot/
      backend/    Spring Boot 3 (Java 17): the API, database, orders, invoices, counter billing, admin pages
      frontend/   React 18 + Vite: the whole shop (home, shop, toy page, bag and checkout, login, orders ...)

## Run it while you work (two windows)
1. Backend:   cd backend && mvn spring-boot:run          (http://localhost:8080)
2. Frontend:  cd frontend && npm install && npm run dev   (open http://localhost:5173)
   Vite forwards /api and /uploads to Spring Boot, so no extra settings are needed.

## One app for production
    cd frontend && npm run deploy      (builds React and copies it into backend/src/main/resources/static)
    cd ../backend && mvn spring-boot:run   (the whole shop is now at http://localhost:8080)

Spring Boot's SpaController sends /shop, /toy/5, /bag ... to index.html so React shows the right page.
`npm run deploy` builds the React app into the Spring Boot project. Only invoice.html stays a plain page.

## What is React and what is not (yet)
React: home (banner slider with photos and videos, category tiles, budget tiles, new arrivals, reels, trending, offer),
shop with the Filters drawer, toy page (photo gallery, tabs, video), bag and checkout, login / register / admin tab,
forgot and reset password, my orders (pay now, invoice link), wishlist, contact, bulk enquiry, policy pages.
The admin panel is React too: /admin (staff sign-in: /admin-login). Only the printable invoice /invoice.html is a plain page.

**Database: MySQL.** See README-MYSQL.md (docker-compose.yml, environment variables, backups, going live).

## Same settings as before
Admin login, Razorpay keys, database (H2 file in ./data), uploads folder, invoices: see backend/README.md.


## Redesigned React admin
The admin workspace and staff sign-in are now React routes:
- Staff sign-in: http://localhost:5173/admin-login
- Admin workspace: http://localhost:5173/admin

The React admin uses the existing Spring Boot admin APIs and the existing token stored after staff sign-in. It includes overview metrics, product editing, order status updates, category/customer/enquiry views, stock updates and homepage content summaries. The legacy admin HTML/JS files are retained as a fallback/reference; they are no longer the primary admin interface.

Before production, review admin role authorization on every API endpoint, change seeded/default credentials, configure a persistent production database, verify payment signature/webhook handling, and test all workflows with real test accounts.


## Age filters and product discounts

- Product minimum and maximum ages are entered in **years** (0–1 years represents 0–12 months). Age groups use non-overlapping ranges, so a product for 1–3 years does not also appear in 0–12 months. The shop also supports sorting by youngest-first and oldest-first.
- In Admin → Products, enter **MRP / List price** and **Selling price** separately. Example: MRP ₹2,000 and Selling price ₹1,599. The storefront shows ₹1,599 as the payable price, ₹2,000 crossed out, and the calculated discount percentage. Cart, orders and billing continue to use `price` (the selling price).
- The backend adds an `mrp` column using Hibernate schema update. Existing products without an MRP continue to display at their current selling price; when edited in the new admin form, MRP defaults to the current selling price.
