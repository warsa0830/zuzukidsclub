import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// While you work (npm run dev) the React app runs on :5173 and forwards API calls to Spring Boot on :8080.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { "/api": "http://localhost:8080", "/uploads": "http://localhost:8080" }
  }
});
