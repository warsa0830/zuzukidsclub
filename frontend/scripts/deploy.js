// Copies the built React app into the Spring Boot project, so one jar serves the whole shop.
import fs from "fs";
import path from "path";

const dist = path.resolve("dist");
const out = path.resolve("../backend/src/main/resources/static");
const keep = new Set(["invoice.html"]); // the printable invoice page is not part of the React app

for (const f of fs.readdirSync(out)) {
  if (f.endsWith(".html") && !keep.has(f)) fs.rmSync(path.join(out, f)); // old shop pages
}
fs.rmSync(path.join(out, "assets"), { recursive: true, force: true });
fs.cpSync(dist, out, { recursive: true });
console.log("React app copied to", out);
