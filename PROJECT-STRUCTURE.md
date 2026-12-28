# Project structure

## Backend (Spring Boot, layered MVC)

```
backend/src/main/java/com/blockparty/toys/
  ToysApplication.java        starts the app
  controller/                 C: web endpoints (/api/...), they only take the request and call a service or repository
  service/                    business logic (shipping, notifications, OTP, mail, payments, stock, pincode, invoice numbers)
  repository/                 database access (Spring Data JPA interfaces)
  model/                      M: database entities (Order, Toy, AppUser, ...)
  dto/                        request objects sent by the browser (OrderRequest)
  client/                     calls to outside services (Shiprocket)
  security/                   login tokens (Auth) and rate limiting
  exception/                  one place that turns errors into JSON answers (ApiErrors)
  config/                     web config, first-start data (DataSeeder), startup report
backend/src/main/resources/   application.properties, seed-toys.json
```

Flow of a request: browser -> controller -> service -> repository -> database (model objects travel between them).

## Frontend (React, the V of MVC)

```
frontend/src/
  main.jsx, App.jsx           start and routes
  pages/                      V: one file per screen (Home, Shop, Bag, Orders, Login, Admin ...)
  components/                 V: reusable pieces (Layout, ToyCard, AdminParts ...)
  context/store.jsx           app state (bag, user, wishlist)
  services/api.js             every call to the backend
  utils/                      helpers (util.jsx, xlsx.js)
  styles/                     index.css, admin.css
```
