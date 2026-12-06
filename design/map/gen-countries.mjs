// Builds app/src/main/assets/countries.bin: country outlines for the Map tab's "countries" style.
// Source: Natural Earth 50m countries (world-atlas), simplified with topojson-simplify.
// Format (big-endian): "CTRY", u16 country count; per country: 2 ASCII bytes ISO alpha-2 ("--" if
// unknown), u16 ring count; per ring: u16 point count, then i16 lon×180, i16 lat×180 per point.
// Rings entirely south of 58°S (Antarctica) are dropped: the map is cut off there.
// Run with world-atlas, topojson-client, topojson-simplify and i18n-iso-countries installed:
//   node gen-countries.mjs <out path> [keep fraction, default 0.12]
import {feature} from 'topojson-client';
import {presimplify, quantile, simplify} from 'topojson-simplify';
import countries from 'i18n-iso-countries';
import fs from 'fs';
import {createRequire} from 'module';
const require = createRequire(import.meta.url);

const keep = Number(process.argv[3] ?? 0.12);
let topo = JSON.parse(fs.readFileSync(require.resolve('world-atlas/countries-50m.json')));
topo = presimplify(topo);
topo = simplify(topo, quantile(topo, 1 - keep));
const fc = feature(topo, topo.objects.countries);

const out = [];
const u16 = v => { const b = Buffer.alloc(2); b.writeUInt16BE(v); out.push(b); };
const i16 = v => { const b = Buffer.alloc(2); b.writeInt16BE(Math.round(v * 180)); out.push(b); };
out.push(Buffer.from('CTRY'));
const entries = [];
let points = 0;
for (const f of fc.features) {
  const g = f.geometry;
  if (!g) continue;
  const polys = g.type === 'MultiPolygon' ? g.coordinates : [g.coordinates];
  const rings = polys.flat().filter(r => r.length >= 4 && r.some(([, lat]) => lat > -58));
  if (!rings.length) continue;
  const a2 = (f.id && countries.numericToAlpha2(f.id)) || '--';
  entries.push({a2, rings});
}
u16(entries.length);
for (const {a2, rings} of entries) {
  out.push(Buffer.from(a2.slice(0, 2), 'ascii'));
  u16(rings.length);
  for (const r of rings) { u16(r.length); for (const [lon, lat] of r) { i16(lon); i16(lat); points++; } }
}
fs.writeFileSync(process.argv[2] ?? 'countries.bin', Buffer.concat(out));
console.log('countries', entries.length, 'points', points, 'unknown', entries.filter(e => e.a2 === '--').length);
