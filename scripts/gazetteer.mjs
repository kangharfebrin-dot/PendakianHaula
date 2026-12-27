import fs from "node:fs"
const borders="mapdata/ne_10m_admin_1_states_provinces.geojson"
if(!fs.existsSync(borders)){
  const r=await fetch("https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_10m_admin_1_states_provinces.geojson")
  if(!r.ok)throw Error(r.status)
  fs.writeFileSync(borders,Buffer.from(await r.arrayBuffer()))
}
const features=JSON.parse(fs.readFileSync(borders)).features.filter(f=>f.properties.adm0_a3=="IDN")
const areas=[]
for(const f of features){
  const polys=f.geometry.type==='Polygon'?[f.geometry.coordinates]:f.geometry.coordinates
  for(const [ring] of polys){
    let west=180,east=0,north=-90,south=90
    for(const [x,y] of ring){
      west=Math.min(west,x);east=Math.max(east,x);north=Math.max(north,y);south=Math.min(south,y)
    }
    let label=f.properties.name
    if(label.startsWith("Papua"))label="Papua"
    if(label==="Kalimantan Timur" && north>3.0)label="Kalimantan"
    areas.push({ring,west,east,north,south,label})
  }
}
function region(x,y){
  for(let {ring,west,east,north,south,label} of areas){
    if(x<west||x>east||y<south||y>north)continue
    let inside=false
    for(let i=1;i<ring.length;i++){
      let [a,b]=ring[i-1],[c,d]=ring[i]
      if((b>y)!=(d>y)&&x<(c-a)*(y-b)/(d-b)+a)inside=!inside
    }
    if(inside)return label
  }
  return "Indonesia"
}
let routes={
  kerinci:"Kersik Tuo",
  lawu:"Cemoro Sewu",
  prau:"Patak Banteng, Dieng, Kalilembu, Wates",
  merbabu:"Selo, Suwanting, Cuntel, Thekelan, Wekas",
  gede:"Cibodas, Gunung Putri, Selabintana",
  pangrango:"Cibodas, Gunung Putri, Selabintana",
  rinjani:"Senaru, Sembalun, Torean",
  ciremai:"Apuy, Palutungan, Linggarjati",
  semeru:"Ranu Pani"
}
const featured='rinjani prau merbabu lawu semeru ciremai kerinci gede pangrango slamet sumbing sindoro papandayan bromo merapi argopuro arjuno welirang raung ijen batur agung tambora latimojong rantemario gede burangrang cikuray salak galunggung guntur andong ungaran muria sumbing telomoyo kembang penanggungan bongkok tangkubanparahu sorikmarapi marapi talang singgalang sibayak sinabung sibualbuali leuser dempo pangulubao pesagi rajabasa rajamandala bukittunggul sibuatan puyeng puntang arjuno panderman buthak kelud klabat karangetang soputan binaiya rinjani bukitraya tambora mutis inerie kelimutu sirung doroncanga latimojong trikora mandala jayawijaya jaya cartensz puncakjaya'.split(' ')
const names=fs.readFileSync(process.argv[2]||'mapdata/all.tsv','utf8').trim().split(/\r?\n/).map(row=>{
  const [name,lat,lon,ele]=row.split('\t')
  if(!lat||!lon)return null
  let id=name.toLowerCase().replace(/^(gunung|mount|gn\.?|g\.|mt\.?|bukit|puncak|buntu)\s+/,'').replaceAll(/[^a-z]/g,'').replace('ceremai','ciremai').replace('sindara','sindoro')
  let area=region(+lon,+lat)
  const meters=+ele>0 && +ele<5000 ? Math.round(+ele) : 0
  let display=name, note=""
  if(id==="cereme" && Math.abs(+lat+6.893)<.015 && Math.abs(+lon-108.407)<.015) {
    id="ciremai"; display="Gunung Ciremai"; note="Nama di peta OSM • Gunung Cereme (Ceremai)"
  }
  if(name==="Bukit Raya" && meters===2300) id="bukitraya"
  if(id==="kerinci" && meters>3500)area="Jambi / Sumatera Barat"
  if(id==="lawu" && meters>3000)area="Jawa Tengah / Jawa Timur"
  if(id==="rinjani" && meters>3500)display="Gunung Rinjani"
  const route=routes[id]&&meters>=1900?routes[id]:""
  return {name:display,lat,lon,meters,area,id,route,note}
}).filter(Boolean).sort((a,b)=>b.meters-a.meters || a.name.localeCompare(b.name))
const priority=[]
for(const id of new Set(featured)){
  let p=names.find(a=>a.id===id && a.meters>=1400)
  if(p)priority.push(p)
}
const list=[...new Set([...priority,...names])]
// Spread the detail budget over different mountain ranges.
const details=[...priority]
for(const p of names) {
  if(details.length>=220 || p.meters<1300) break
  if(details.every(q=>Math.hypot(+p.lat-q.lat,+p.lon-q.lon)>.095))details.push(p)
}
const output=list.map(p=>[p.name,p.area,p.lat,p.lon,p.meters||"",p.route,p.note].join("\t")).join("\n")
fs.writeFileSync("app/src/main/assets/peaks.tsv",output+'\n')
fs.writeFileSync("scripts/detail.tsv",details.map(p=>p.lat+"\t"+p.lon+"\t"+p.name).join("\n")+'\n')
console.log(list.length,"peaks;",priority.length,"featured;",details.length,"high detail")
console.log(list.filter(x=>x.route).map(x=>x.name+" "+x.area+" "+x.meters))
