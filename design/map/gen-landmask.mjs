// Builds app/src/main/assets/land.bin: a 0.5° land/sea bit grid for the Map tab's dotted world.
// Rows run from 90°N southwards, columns from 180°W eastwards; each cell is sampled at its centre.
// Bits are packed MSB-first, row-major. Header: "LAND", u16 cols, u16 rows (big-endian).
// Run with d3-geo, topojson-client and world-atlas (Natural Earth 50m land) installed:
//   node gen-landmask.mjs <out path>
import {geoBounds, geoContains} from 'd3-geo';
import {feature} from 'topojson-client';
import fs from 'fs';
import {createRequire} from 'module';
const require = createRequire(import.meta.url);
const topo = JSON.parse(fs.readFileSync(require.resolve('world-atlas/land-50m.json')));
const land = feature(topo, topo.objects.land);
// One feature per polygon with its bounding box, so each cell is only tested against nearby land.
const polys = land.features.flatMap(f => f.geometry.type === 'MultiPolygon'
  ? f.geometry.coordinates.map(c => ({type: 'Polygon', coordinates: c}))
  : [f.geometry]).map(g => {
    const [[w, s], [e, n]] = geoBounds(g);
    return {g, w, s, e, n};
  });
const inBox = (p, lon, lat) => lat >= p.s && lat <= p.n && (p.w <= p.e ? lon >= p.w && lon <= p.e : lon >= p.w || lon <= p.e);
const STEP = 0.5, COLS = 360 / STEP, ROWS = 180 / STEP;
const bits = new Uint8Array(COLS * ROWS / 8);
let n = 0;
for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) {
  const lat = 90 - (r + 0.5) * STEP, lon = -180 + (c + 0.5) * STEP;
  if (polys.some(p => inBox(p, lon, lat) && geoContains(p.g, [lon, lat]))) { const i = r * COLS + c; bits[i >> 3] |= 0x80 >> (i & 7); n++; }
}
const header = Buffer.alloc(8);
header.write('LAND', 0); header.writeUInt16BE(COLS, 4); header.writeUInt16BE(ROWS, 6);
fs.writeFileSync(process.argv[2] ?? 'land.bin', Buffer.concat([header, Buffer.from(bits)]));
console.log('land cells', n, 'of', COLS * ROWS);
