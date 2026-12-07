import { writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";

const files = [
  "Sgp4.java",
  "Tle.java",
  "ElsetRec.java",
  "TemeGeodeticConverter.java",
  "TlePredictionEngine.java",
];
const repo = "neosensory/tle-prediction-engine";
const base = `tlepredictionengine/src/main/java/com/neosensory/tlepredictionengine`;
const outDir = join(process.cwd(), "app", "src", "main", "java", "com", "neosensory", "tlepredictionengine");
mkdirSync(outDir, { recursive: true });

async function fetchContent(path) {
  const url = `https://api.github.com/repos/${repo}/contents/${path}?ref=master`;
  const res = await fetch(url, { headers: { "User-Agent": "SentinelAtlas", Accept: "application/vnd.github+json" } });
  if (!res.ok) throw new Error(`${res.status} ${res.statusText} ${url}`);
  const json = await res.json();
  return Buffer.from(json.content.replace(/\n/g, ""), "base64");
}

for (const f of files) {
  const buf = await fetchContent(`${base}/${f}`);
  writeFileSync(join(outDir, f), buf);
  console.log(`wrote ${f} (${buf.length} bytes)`);
}

const lic = await fetchContent("LICENSE");
writeFileSync(join(process.cwd(), "THIRD_PARTY_TLE_LICENSE.txt"), lic);
console.log(`wrote THIRD_PARTY_TLE_LICENSE.txt (${lic.length} bytes)`);
