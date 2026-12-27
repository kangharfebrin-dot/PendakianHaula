// Run from project root with Node 22+, after npm ci --prefix scripts.
import fs from "node:fs"
import zlib from "node:zlib"
import {PNG} from "pngjs"
import {setTimeout as delay} from "node:timers/promises"

const cache = "mapdata/dem"
fs.mkdirSync(cache, {recursive:true})
const poly = 'mapdata/indonesia.poly'
if(!fs.existsSync(poly)){
  const r = await fetch("https://download.geofabrik.de/asia/indonesia.poly")
  if(!r.ok) throw Error(r.status)
  fs.writeFileSync(poly,await r.text())
}
const border=fs.readFileSync(poly,'utf8').split(/\r?\n/).map(s=>s.trim().split(/\s+/).map(Number)).filter(a=>a.length===2)
function within(x,y) {
  let inside=false
  for(let i=1;i<border.length;i++){
    let [a,b]=border[i-1], [c,d]=border[i]
    if ((b>y)!=(d>y) && x<(c-a)*(y-b)/(d-b)+a) inside=!inside
  }
  return inside
}
const jobs = new Map()
function add(z,x,y) {jobs.set(z*2**26+x*8192+y, {z,x,y,path:cache+'/'+z+'-'+x+'-'+y+'.deflate'})}
for(let x=774;x<=914;x++) for(let y=490;y<=547;y++){
  let ok = false
  for(let i=-1;i<=2&&!ok;i++) for(let j=-1;j<=2&&!ok;j++) {
    ok=within((x+i)*360/1024-180,Math.atan(Math.sinh(Math.PI*(1-2*(y+j)/1024)))*180/Math.PI)
  }
  if(ok) add(10,x,y)
}
// Optionally densify selected summit areas. A coarse tile is always kept.
if(fs.existsSync("scripts/detail.tsv")){
  for(let line of fs.readFileSync("scripts/detail.tsv","utf8").trim().split(/\r?\n/)){
    const [lat,lon]=line.split("\t").map(Number)
    if(!Number.isFinite(lat+lon))continue
    let x=(lon+180)*4096/360,y=(1-Math.asinh(Math.tan(lat*Math.PI/180))/Math.PI)*2048
    for(let i=Math.floor(x-.65);i<=Math.floor(x+.65);i++)
      for(let j=Math.floor(y-.65);j<=Math.floor(y+.65);j++)add(12,i,j)
  }
}
function convert(a) {
  let {width,height,data}=PNG.sync.read(a)
  if(width!==256||height!==256)throw Error("Bad DEM size")
  const raw=Buffer.alloc(256*256*2)
  // Integer metres above sea level. Delta predictor per scanline, split low and high bytes.
  for(let y=0;y<256;y++){
    let prev=0
    for(let i=y*256;i<(y+1)*256;i++){
      let v=Math.max(0,Math.round(data[4*i]*256+data[4*i+1]+data[4*i+2]/256-32768))
      let d=v-prev
      raw[i]=d&255
      raw[65536+i]=(d>>8)&255
      prev=v
    }
  }
  return zlib.deflateSync(raw,{level:7})
}
let done=0,failed=0
const queue = Array.from(jobs.values()).filter(t=>!fs.existsSync(t.path))
console.log(jobs.size,'tiles,',queue.length,'remaining')
async function worker(){
  while(queue.length){
    let {z,x,y,path}=queue.pop()
    for(let n=0;n<6;n++){
      try{
        let r=await fetch('https://elevation-tiles-prod.s3.amazonaws.com/terrarium/'+z+'/'+x+'/'+y+'.png',{signal:AbortSignal.timeout(40000)})
        if(!r.ok)throw Error(r.status)
        const data=convert(Buffer.from(await r.arrayBuffer()))
        fs.writeFileSync(path+'.tmp',data)
        fs.renameSync(path+'.tmp',path)
        if(++done%100===0) console.log(done,'done,',queue.length,'remaining')
        break
      }catch(e){
        if(n===5){console.error(path,e);failed++} else await delay(500*2**n)
      }
    }
  }
}
await Promise.all(Array.from({length:5},worker))
if(failed)throw Error(failed+' missing')
const file="app/src/main/assets/terrain.bin"
fs.mkdirSync("app/src/main/assets",{recursive:true})
const fd=fs.openSync(file+'.tmp','w')
let header=Buffer.alloc(8+jobs.size*12)
header.write("HDEM")
header.writeInt32BE(jobs.size,4)
let i=8,offset=header.length
for(let [key,t] of jobs){
  let size=fs.statSync(t.path).size
  header.writeInt32BE(key,i)
  header.writeInt32BE(offset,i+4)
  header.writeInt32BE(size,i+8)
  i+=12;offset+=size
}
fs.writeSync(fd,header)
for(let t of jobs.values())fs.writeSync(fd,fs.readFileSync(t.path))
fs.closeSync(fd)
fs.renameSync(file+'.tmp',file)
console.log('Terrain bytes',offset)
