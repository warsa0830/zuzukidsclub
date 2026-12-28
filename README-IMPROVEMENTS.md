# ZuzuKidsClub – improvement update

This update is based on the Fix1 project that the user confirmed runs locally.

## Included changes
- Added a React admin catalog workspace for category management (create, rename, delete).
- Added React homepage banner management (create, edit, show/hide, delete).
- Added React toy reel management (create, show/hide, delete) using the existing Spring Boot admin endpoints.
- Added product deletion action in the React admin products table.
- Corrected admin revenue KPI to count paid, shipped and delivered orders rather than every non-cancelled order.
- Preserved a product's existing sub-category when editing it.
- Changed the storefront admin shortcut to the React `/admin` route.
- Removed placeholder contact details from the storefront header and linked customers to Contact.

## Run locally (Windows)
Terminal 1:
```powershell
cd backend
mvn spring-boot:run
```

Terminal 2:
```powershell
cd frontend
npm install
npm run dev
```

Store: http://localhost:5173  
Admin: http://localhost:5173/admin  
Admin login: http://localhost:5173/admin-login

## Production build and deployment
```powershell
cd frontend
npm run build
npm run deploy
```
`npm run deploy` copies the Vite `dist` output into the Spring Boot static resources folder. Then rebuild/restart the backend JAR to serve the updated frontend.

## Important verification notes
- The source ZIP was updated, but a fresh `npm run build` could not be completed in this environment because dependency installation did not finish. Please run the build locally and share any remaining errors.
- Payment gateway, production database migration, security hardening, hosting/domain setup, image/video upload limits, backups, and end-to-end order tests still require environment-specific verification.
- The reel and banner forms accept existing upload paths or secure HTTPS URLs; the actual upload workflow remains the existing backend upload endpoint.
- This is not a claim of a 10/10 or production certification. A launch score should be assigned only after functional, security, responsive, performance and deployment tests pass.
