/**
 * Kiểm quy tắc import giữa bốn lớp của `src/`. Chạy: npm run verify:arch
 *   app/        được import features/, shared/, domains/
 *   features/X  được import shared/, domains/ và chính nó, không import feature khác hay app/
 *   shared/     được import shared/, domains/
 *   domains/    chỉ được import domains/, không dùng React, Refine hay thư viện giao diện
 */
import { readdirSync, readFileSync, statSync } from "node:fs";
import { relative, resolve } from "node:path";

const SRC = resolve(process.cwd(), "src");

/** Các gói giao diện mà `domains/` không được import. */
const UI_PACKAGES = [
  /^react($|-dom|-router|-hook-form)/,
  /^@refinedev\//,
  /^@tanstack\//,
  /^@radix-ui\//,
  /^lucide-react$/,
  /^sonner$/,
  /^recharts$/,
  /^cmdk$/,
  /^vaul$/,
  /^next-themes$/,
  /^class-variance-authority$/,
];

function walk(dir, out = []) {
  for (const entry of readdirSync(dir)) {
    const full = resolve(dir, entry);
    if (statSync(full).isDirectory()) walk(full, out);
    else if (/\.(ts|tsx)$/.test(entry)) out.push(full);
  }
  return out;
}

/** Mọi đường dẫn import, export-from và import động trong một file. */
function importsOf(source) {
  const out = [];
  const pattern = /(?:\bfrom|\bimport)\s*\(?\s*["']([^"'\n]+)["']/g;
  let match;
  while ((match = pattern.exec(source)) !== null) out.push(match[1]);
  return out;
}

/** Đổi đường dẫn import thành đường dẫn tính từ `src/`. Trả null nếu là gói npm. */
function resolveImport(fromFile, specifier) {
  if (specifier.startsWith("@/")) return specifier.slice(2);
  if (specifier.startsWith(".")) {
    const rel = relative(SRC, resolve(fromFile, "..", specifier)).replace(/\\/g, "/");
    return rel.startsWith("..") ? null : rel;
  }
  return null;
}

const segment = (path, index) => path.split("/")[index] ?? "";

const violations = [];
const files = walk(SRC);

for (const file of files) {
  const from = relative(SRC, file).replace(/\\/g, "/");
  const layer = segment(from, 0);
  const module = segment(from, 1);
  const source = readFileSync(file, "utf8");

  for (const specifier of importsOf(source)) {
    const target = resolveImport(file, specifier);
    const report = (reason) => violations.push({ from, specifier, reason });

    if (target === null) {
      if (layer === "domains" && UI_PACKAGES.some((re) => re.test(specifier))) {
        report("domains/ is plain TypeScript — no React, Refine or UI packages");
      }
      continue;
    }

    const targetLayer = segment(target, 0);
    const targetModule = segment(target, 1);

    if (layer === "domains" && targetLayer !== "domains") {
      report(`domains/ may import only domains/, not ${targetLayer}/`);
    }
    if (layer === "shared" && (targetLayer === "features" || targetLayer === "app")) {
      report(`shared/ may not import ${targetLayer}/ — move the dependency down into shared/`);
    }
    if (layer === "features" && targetLayer === "app") {
      report("features/ may not import app/ — what it needs belongs in shared/");
    }
    if (layer === "features" && targetLayer === "features" && targetModule !== module) {
      report(
        `features/${module} may not import features/${targetModule} — ` +
          "put what both need in domains/ or shared/, or make them one feature",
      );
    }
  }
}

console.log(`verify:arch — checked ${files.length} files`);

if (violations.length > 0) {
  console.error(`${violations.length} violation(s):`);
  for (const v of violations) {
    console.error(`  ${v.from}\n    import "${v.specifier}"\n    → ${v.reason}`);
  }
  process.exit(1);
}

console.log("clean — no dependency rule broken.");
