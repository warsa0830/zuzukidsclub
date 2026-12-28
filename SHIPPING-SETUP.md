# Courier shipping (Shiprocket) - setup

One Shiprocket account gives you the couriers you enable there (Delhivery, Xpressbees, Ecom Express/Ekart,
DTDC, Blue Dart surface/air, Shadowfax, India Post ...). The shop talks only to Shiprocket.

## 1. Shiprocket side
1. Create a Shiprocket account and complete KYC. Add wallet balance (shipments are paid from it).
2. Settings > Pickup Addresses: add your shop address. Note its **nickname** and **pincode**.
3. Settings > Couriers: switch on the couriers you want (this is where Delhivery, Blue Dart Air etc. are enabled).
4. Settings > API > Configure > **Create an API User**. Use a NEW email address (not your login email).
5. (Optional but recommended) Settings > API > Webhooks: add `https://YOUR-DOMAIN/api/shipping/track-hook`
   and a secret token (sent as `x-api-key`). The URL must not contain the word "shiprocket".

## 2. Environment variables (backend)
| Variable | Meaning |
|---|---|
| SHIPROCKET_EMAIL / SHIPROCKET_PASSWORD | the API user from step 4 |
| SHIPROCKET_PICKUP_LOCATION | pickup address nickname (default `Primary`) |
| SHIP_PICKUP_PINCODE | 6-digit pincode of that address |
| SHIPROCKET_WEBHOOK_TOKEN | same secret as in the webhook settings |
| SHIP_DEFAULT_ITEM_GRAMS / SHIP_PACKAGING_GRAMS / SHIP_BOX_CM | fallback weight per toy (400), box weight (150), parcel size (25x20x12) |

Without the email the shipping box stays hidden and the old manual tracking-number box works as before.

## 3. How it works
* Admin > Products: each toy has **Weight (grams)**. Courier price depends on it.
* Admin > Orders > open an order > **Courier shipping**: *Get courier rates* shows every courier with price and
  days; *Ship with cheapest / fastest* or the *Ship* button on one row books it, asks for pickup and fetches the label.
* The order becomes SHIPPED with the AWB. Delivered updates (webhook, plus a check every 30 minutes) move it to DELIVERED.
* The real courier charge is saved on the order and used by the Profit page instead of the pincode estimate.
* Customers see courier, tracking number, status and a Track link on their Orders page.

## 4. Test before going live
Shiprocket has no sandbox. Book ONE real test order to your own address, then press *Cancel shipment*.
Check in the Shiprocket panel that: the state/city/pincode are right, the COD amount equals the order total,
the weight matches, and the label prints.

---

# Mobile OTP login and sign-up (Twilio Verify)

Keys needed (backend environment variables):

| Variable | Where to find it |
|---|---|
| TWILIO_ACCOUNT_SID | Twilio Console home page (starts with `AC`) |
| TWILIO_AUTH_TOKEN | Twilio Console home page (click to reveal) |
| TWILIO_VERIFY_SERVICE_SID | Console > Verify > Services > create a service named "ZuzuKidsClub" (that name appears in the SMS); copy its Service SID (starts with `VA`) |

Without these three the OTP is printed in the backend console, so you can test locally.
A Twilio trial account can only send to phone numbers you have verified in the Twilio console.

---

# Customer messages: SMS, WhatsApp (Twilio) and email

Same Twilio Account SID / Auth Token as the OTP. Extra variables:

| Variable | Meaning |
|---|---|
| NOTIFY_EVENTS | which events send a message: `ORDER_CONFIRMED`, `SHIPPED`, `OUT_FOR_DELIVERY`, `DELIVERED` (comma separated). Default: `ORDER_CONFIRMED,OUT_FOR_DELIVERY,DELIVERED` |
| NOTIFY_SMS / NOTIFY_WHATSAPP / NOTIFY_EMAIL | `true` / `false` per channel (SMS and WhatsApp default false, email true) |
| TWILIO_SMS_FROM | your Twilio phone number, e.g. `+14155550123` (or use TWILIO_MESSAGING_SERVICE_SID, starts with `MG`) |
| TWILIO_WHATSAPP_FROM | `whatsapp:+14155238886` (the sandbox number shown in the Twilio console) |

Email uses the normal mail settings. For Gmail:
SPRING_MAIL_HOST=smtp.gmail.com, SPRING_MAIL_PORT=587, SPRING_MAIL_USERNAME=you@gmail.com,
SPRING_MAIL_PASSWORD=<Gmail app password>, SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true,
SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true, MAIL_FROM=you@gmail.com

Each event is sent once per order. If Twilio is not set up, the message is printed in the backend console.


---

# Twilio setup, step by step (menu names in the Twilio console can change a little)

1. **Account SID and Auth Token:** Twilio Console home page. -> TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN
2. **OTP (Verify):** Verify > Services > create a service named "ZuzuKidsClub". -> TWILIO_VERIFY_SERVICE_SID (starts with VA)
3. **SMS number:** Phone Numbers > get a number (a trial account gets one). -> TWILIO_SMS_FROM (like +14155550123)
   On a trial account, add every phone you test with under Verified Caller IDs.
4. **WhatsApp sandbox (testing):** Messaging > Try it out > Send a WhatsApp message. It shows the sandbox number and a
   "join ..." code. Each test phone sends that code to the sandbox number once. -> TWILIO_WHATSAPP_FROM=whatsapp:+14155238886
5. **WhatsApp for real customers:** register your own WhatsApp sender (Messaging > Senders > WhatsApp senders), then create the
   four templates below in Messaging > Content Template Builder (category: Utility, language: English), submit them to WhatsApp
   and wait for approval (Twilio says this usually takes 5 minutes to 24 hours). Paste each template's Content SID (starts with HX):
   TWILIO_WA_TPL_ORDER_CONFIRMED, TWILIO_WA_TPL_SHIPPED, TWILIO_WA_TPL_OUT_FOR_DELIVERY, TWILIO_WA_TPL_DELIVERED

## Template wording (the variable order matters)

| Event | Template text | {{1}} {{2}} {{3}} {{4}} |
|---|---|---|
| ORDER_CONFIRMED | Hi {{1}}, your ZuzuKidsClub order {{2}} for Rs {{3}} is confirmed. We will message you when it ships. | name, order id, total |
| SHIPPED | Hi {{1}}, your ZuzuKidsClub order {{2}} has shipped via {{3}}. Tracking number: {{4}}. | name, order id, courier, tracking no. |
| OUT_FOR_DELIVERY | Hi {{1}}, your ZuzuKidsClub order {{2}} is out for delivery today. {{3}} | name, order id, payment note ("Please keep Rs 858 ready." or "Your order is already paid.") |
| DELIVERED | Hi {{1}}, your ZuzuKidsClub order {{2}} has been delivered. Thank you for shopping with us! | name, order id |

When a template has no SID set, WhatsApp falls back to a plain text message. That only works in the sandbox or within 24 hours
after the customer last wrote to you.


---

# Email through Twilio SendGrid (the "Send an email" card in Twilio)

| Variable | Meaning |
|---|---|
| SENDGRID_API_KEY | SendGrid > Settings > API Keys > create a key with "Mail Send" permission |
| SENDGRID_FROM_EMAIL | an address you verified in SendGrid > Settings > Sender Authentication (single sender is enough to start) |
| SENDGRID_FROM_NAME | name shown to customers (default ZuzuKidsClub) |

If both are set, every email (order confirmation, password reset, order messages) goes through SendGrid.
If not, normal SMTP such as Gmail (spring.mail.*) is used. When the app starts, a "what is switched on" report is printed in the console.
