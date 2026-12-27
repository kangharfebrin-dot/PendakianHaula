// Natural Earth, 1:50m, public domain. Only keep the region visible at overview zoom.
import fs from 'node:fs'
const source='mapdata/earth.geojson'
if(!fs.existsSync(source)){
  const r=await fetch("https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_50m_admin_0_countries.geojson")
  if(!r.ok)throw Error(r.status)
  fs.writeFileSync(source,Buffer.from(await r.arrayBuffer()))
}
const countries=JSON.parse(fs.readFileSync(source)).features
const items=[]
for(let country of countries){
  let local=country.properties.ADM0_A3=="IDN"
  let polys=country.geometry.type=="Polygon"?[country.geometry.coordinates]:country.geometry.coordinates
  for(let [ring] of polys){
    if(!ring.some(([lon,lat])=>lon>=20 && lon<=180 && lat<68 && lat> -68))continue
    let data=Buffer.alloc(5+8*ring.length)
    data.writeUInt8(local?1:0)
    data.writeInt32BE(ring.length,1)
    ring.forEach(([x,y],i)=>{
      data.writeFloatBE((x+180)/360,5+i*8)
      data.writeFloatBE((1-Math.asinh(Math.tan(Math.max(-85,Math.min(85,y))*Math.PI/180))/Math.PI)/2,9+i*8)
    })
    items.push(data)
  }
}
let count=Buffer.alloc(4)
count.writeInt32BE(items.length)
fs.writeFileSync('app/src/main/assets/overview.dat',Buffer.concat([count,...items]))
console.log(items.length, 'polygons')
