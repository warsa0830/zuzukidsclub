# ZuzuKidsClub

Spring Boot 3 (Java 17) shop with customer login, a bag and checkout, and an admin panel.

    mvn spring-boot:run      # then open http://localhost:8080

## Admin panel
Open http://localhost:8080/admin.html and log in with
- email: warsa0830@gmail.com
- password: Admin@123

Change them BEFORE going live (the admin is created only on the first start):

    ADMIN_EMAIL=you@yourshop.com  ADMIN_PASSWORD=a-strong-password  mvn spring-boot:run

The admin page lets you add, edit and delete toys, upload photos, change stock, hide toys, and update order status.

## Data
- Database: ./data (H2 file). Back this folder up. For production switch spring.datasource.* to PostgreSQL or MySQL.
- Uploaded photos: ./uploads

## Customers
Customers register or log in at /login.html. Checkout needs a login. A login stays active until the customer logs out.

## Online payments
Set RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET and APP_BASE_URL. Online orders start as PAYMENT_PENDING;
mark them PAID in the admin Orders tab (a Razorpay webhook can do this automatically later).
Cash on delivery works without keys.

## Database
H2 (embedded, file mode) through Spring Data JPA / Hibernate. Files: ./data/toysdb.mv.db.
Tables: toys, toy_features, toy_images, app_users, orders, order_items, password_resets.
To move to PostgreSQL: add the org.postgresql:postgresql dependency and set
spring.datasource.url / username / password (and remove the h2 dependency).

## Forgot password
/forgot.html sends a one-hour reset link. Without SMTP settings the link is printed in the server console
(fine for testing). For real emails set SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME and
SPRING_MAIL_PASSWORD (plus the two SMTP flags listed in application.properties).

## My orders
/orders.html shows the logged-in customer's orders and their status.

## Admin login
Customers use the 👤 icon (Login / Register). Shop staff use the small "Admin login" link in the footer, which opens
login.html?next=admin.html. After an admin logs in, a ⚙ icon appears in the header. Only accounts with the ADMIN role
can use the admin API, whatever URL is typed. Remove the footer link if you prefer to keep it private.

## Limits
- Login: 5 wrong attempts per email and 20 per address in 15 minutes.
- Forgot password: 5 requests per address and 3 emails per account per hour.
- Sign-up: 10 per address per hour.
Counters are kept in memory and reset when the server restarts.

## Paying again
On My Orders, an online order that is still PAYMENT_PENDING has a "Pay now" button that creates a new payment link.

## Search
- A 🔍 icon in the header opens a search box on every page (toy names, categories, descriptions and features).
  Typing shows quick suggestions; on the Shop page the toy list filters while you type (/shop.html?q=blocks).
- Admin page: search toys (name, category, id, hidden, sold out) and orders (number, customer, mobile, city, toy, status).
- My Orders: search by order number, toy, status or city.

## Login with mobile number
Customers can log in with their email or their 10-digit mobile number (+91 and spaces are accepted).
The mobile number is now required at sign-up and must be unique. Accounts created earlier without a number can
still log in with their email. Forgot password also accepts a mobile number; the reset link is emailed to the
registered email address (no SMS is sent).

## Toy-store layout (inspired by common Indian toy shops)
Header with Shop By Age and Shop By Category menus, bag showing "N items / total", wishlist page, login popup,
search, quick view on every toy, Bulk Enquiry and Contact pages (messages are saved and shown in the admin
Enquiries tab), policy pages (draft text, replace with your own), WhatsApp button (edit the number in the page
footer area of each html file: wa.me/910000000000) and a scroll-to-top button.

## Admin login (separate)
Staff sign in at /admin-login.html (its own page, not the shop header). Only ADMIN accounts can use it, wrong
attempts are limited, and every sign-in gives a new token. Customers sign in with the 👤 icon; a staff account
cannot use that popup. The admin panel is /admin.html. A small "Staff" link sits in the footer; delete it if you
want the address kept private.

## Look
Soft pink and coral shop with a classic centred header (menu links either side of the logo, thin line icons) and
a simple dark footer. Search opens from the magnifier icon.

## Signing in as admin
The normal sign-in (👤 icon popup or /login.html) also accepts the admin account and sends it straight to the admin
panel. /admin-login.html is a separate staff page that only accepts admin accounts.

## Adding more admins
Admins cannot register themselves. A signed-in admin opens Admin > "Team & users" to create a new admin
(name, email, password) or to press "Make admin" / "Remove admin" next to any account. You cannot change your own role.
The very first admin comes from ADMIN_EMAIL / ADMIN_PASSWORD on the first start.

## Admin requests (manual approval)
A new staff member opens the sign-in page > Admin tab > "Request admin access". The account is created as
"admin request (waiting)" and cannot use the admin panel. An existing admin opens Admin > "Team & users",
checks the person (for example by phone) and presses Approve (or Reject). Only after approval can they sign in as admin.
Requests are limited to 3 per hour per address.

## Looking inside the database
- Quick look: the admin page shows toys, orders, enquiries and users (Team & users).
- Full database viewer (only on your own computer): start with H2_CONSOLE=true, open http://localhost:8080/h2-console,
  JDBC URL jdbc:h2:file:./data/toysdb, user sa, empty password. Run the app from the same folder so ./data is found.
  Windows:  set H2_CONSOLE=true && mvn spring-boot:run      Mac/Linux:  H2_CONSOLE=true mvn spring-boot:run
- Tables: app_users, toys, toy_features, toy_images, orders, order_items, enquiries, password_resets.
- Passwords and reset tokens are stored hashed and cannot be read. Never share the app_users.token column or the data folder.

## Budget, reels and invoices
- Home: Shop by category tiles, Shop by budget tiles (also on the Shop page with sorting), and "Toy reels" (short videos).
- Admin > Videos: upload an MP4/WEBM (up to 30 MB) or paste a https:// link, link it to a toy, hide or delete it.
- Invoices: Admin > Orders > "Invoice" opens a printable tax invoice (Print / Save as PDF) and creates the invoice number
  the first time. Customers see "View invoice" in My Orders once it exists. Set your shop details with the environment
  variables SHOP_NAME, SHOP_ADDRESS, SHOP_GSTIN, SHOP_PHONE, SHOP_EMAIL and INVOICE_PREFIX.
- Each toy has a "GST % (included in price)" field (default 12). Confirm the correct rate for your toys with your accountant.
  Invoices show GST inside the price; the CGST/SGST or IGST split is not calculated.

## Offline store + online shop on one stock
- One database, one stock. Online orders and counter sales both reduce the same stock through StockService, and
  two sales of the last item at the same moment cannot both succeed (the second gets "stock changed, try again").
- Admin > Counter billing: search a toy or scan its barcode (set the SKU / barcode on the toy), set quantity, optional
  discount and customer, choose Cash / UPI / Card and press Complete sale. An invoice number is created and the
  invoice opens for printing. Store sales appear in Orders with a Store label.
- Admin > Stock history lists every change (online order, store sale, admin edit, cancelled order).
- Pages refresh by themselves: the admin page every 20 seconds, the shop every 30 seconds.
- The counter needs the server and an internet connection; there is no offline mode for the counter yet.

## Shop menu (categories and sub-categories)
The Shop menu is a wide panel of main categories with their sub-categories; every name is a link
(for example shop.html?cat=Art%20%26%20Craft&sub=STEAM). The shop page shows category and sub-category buttons.
Admin > Categories adds, renames (toys follow the new name) and deletes categories. A category can only be deleted when
no toy uses it. In the toy form, pick the category, then its sub-category.

## Product page tabs and video
The toy page (toy.html?id=...) has tabs: Description, Details and, only when the toy has a video, Video.
Admin > Toys & inventory > Add/Edit toy: paste a YouTube or https:// link, or upload an MP4/WEBM file (up to 30 MB).
Open a toy page with #video at the end of the address to land on the Video tab.

## Home banners (photos and videos)
Admin > Home banners: add as many slides as you like, each with a title, a small text, a button and a link
(pick a page from the list or type your own). Choose a photo or a video (upload a file or paste an https:// link),
the layout (full-width with white text, or photo on the right), the order (↑ ↓) and whether it shows.
A video plays to its end, then the next banner appears. Until you change them the home page shows four starting banners.
