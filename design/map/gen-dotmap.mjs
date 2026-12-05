import {geoMercator, geoPath, geoContains} from 'd3-geo';
import {feature} from 'topojson-client';
import fs from 'fs';
const topo = JSON.parse(fs.readFileSync('node_modules/world-atlas/land-50m.json'));
const land = feature(topo, topo.objects.land);
const W=412, H=600;
// extent: SE Asia/Japan to Tasmania
const proj = geoMercator().rotate([-135,0]).fitExtent([[18,96],[W-18,H-40]], {type:'MultiPoint', coordinates:[[98,40],[172,-46]]});
const S=7; let d='';
let n=0;
for (let y=3; y<H; y+=S) for (let x=3; x<W; x+=S) {
  const ll = proj.invert([x,y]); if (geoContains(land, ll)) { d+=`M${x} ${y}h.01`; n++; }
}
const ap = {SYD:[151.177,-33.946],MEL:[144.843,-37.673],BNE:[153.117,-27.384],PER:[115.967,-31.940],ADL:[138.531,-34.945],CBR:[149.195,-35.307],OOL:[153.505,-28.164],HBA:[147.51,-42.836],CNS:[145.755,-16.886],HND:[139.781,35.553],SIN:[103.994,1.364]};
const routes=[['SYD','MEL',6],['SYD','BNE',3],['SYD','PER',2],['ADL','SYD',2],['SYD','HND',1],['MEL','BNE',1],['SYD','CBR',1],['BNE','CNS',1],['MEL','HBA',1],['SYD','OOL',1],['PER','SIN',1],['SIN','SYD',1]];
const path = geoPath(proj);
const r = routes.map(([a,b,c])=>({a,b,c,d:path({type:'LineString',coordinates:[ap[a],ap[b]]}).replace(/(\d+\.\d)\d+/g,'$1')}));
const pts = Object.fromEntries(Object.entries(ap).map(([k,v])=>[k,proj(v).map(z=>+z.toFixed(1))]));
fs.writeFileSync('map.json', JSON.stringify({W,H,dots:d, routes:r, airports:pts}));
console.log('dots',n,'bytes',d.length);
console.log(JSON.stringify(pts));
