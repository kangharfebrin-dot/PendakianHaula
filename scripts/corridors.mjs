// Geographic HGT samples, one arc second apart. Work only with the public
// summit table and precomputed path mask. No user track or phone is read.
import fs from "node:fs"
import assert from "node:assert/strict"
import {createHash} from "node:crypto"
import zlib from "node:zlib"
import {readMasks} from "./trail-grid.mjs"

const budget=595000
const dir="mapdata/skadi/"
const hash = b => createHash("sha256").update(b).digest("hex")
const files = new Map()
fs.mkdirSync(dir,{recursive:true})
for(const line of fs.readFileSync("scripts/skadi.sha256","utf8").trim().split(/\r?\n/)) {
  const [digest,name]=line.split("  ")
  assert.match(name,/^[NS]\d\dE\d{3}\.hgt\.gz$/)
  if (!fs.existsSync(dir+name) && process.argv.includes("--fetch")) {
    const url="https://elevation-tiles-prod.s3.amazonaws.com/skadi/"+name.slice(0,3)+"/"+name
    const res=await fetch(url,{signal:AbortSignal.timeout(90000)})
    assert.equal(res.status,200)
    const data=Buffer.from(await res.arrayBuffer())
    assert.equal(hash(data),digest)
    fs.writeFileSync(dir+name,data,{flag:"wx"})
  }
  const north=(name[0]==="N"?1:-1)*Number(name.slice(1,3))+1
  const west=Number(name.slice(4,7))
  files.set((90-north)*360+west+180,{name,digest})
}
if (process.argv.includes("--download-only")) {
  for (const {name,digest} of files.values()) assert.equal(hash(fs.readFileSync(dir+name)),digest)
  process.exit(0)
}
const list=fs.readFileSync("scripts/detail.tsv","utf8").trim().split(/\r?\n/).slice(0,53)
const side=24, per=3600/side, cols=360*per
const centres=list.map(row=>{
  const [lat,lon,name]=row.split("\t")
  return {x:(+lon+180)*per,y:(90-lat)*per,name,choices:[]}
})
const needed=new Map()
for(const site of centres) {
  for(let v=-9;v<=9;v++) for(let u=-9;u<=9;u++) {
    const x=Math.floor(site.x)+u,y=Math.floor(site.y)+v
    const id=y*cols+x
    const dist=Math.hypot(x+.5-site.x,y+.5-site.y)
    if(dist>9 || !files.has(Math.floor(y/per)*360+Math.floor(x/per)))continue
    if(!needed.has(id))needed.set(id,{x,y,id,hits:0})
    site.choices.push({item:needed.get(id),dist})
  }
}
// Count marked cells in the original z12 trail and landmark masks. The same
// binary input as the national pack is used, independent of local GPX files.
const masks=readMasks("mapdata/trail-mask.bin")
for(const [key,packed] of masks) {
  if(key>>>26!==12)continue
  const x0=((key>>>13)&8191)*256,y0=(key&8191)*256
  const mask=zlib.inflateSync(packed,{maxOutputLength:65536})
  for(let i=0;i<mask.length;i++)if(mask[i]){
    const x=(x0+(i&255)+.5)*cols/1048576
    const y=(90-Math.atan(Math.sinh(Math.PI*(1-2*(y0+(i>>8)+.5)/1048576)))*180/Math.PI)*per
    const item=needed.get(Math.floor(y)*cols+Math.floor(x))
    if(item)item.hits++
  }
}
// Prefer a contiguous core, then real trail blocks connected to that core.
// Give longer corridors to the first ten priority summits.
for(const [rank,site] of centres.entries()){
  const marked=new Set()
  const choices=site.choices.filter(({item,dist})=>dist<1.8||item.hits>0)
  for(let order=0;order<(rank<10?84:52) && choices.length;order++) {
    let best=Infinity,pick=-1
    for(let i=0;i<choices.length;i++){
      const {item,dist}=choices[i]
      const close=[1,-1,cols,-cols].filter(k=>marked.has(item.id+k)).length
      const score=dist<1.35?dist:4+dist*.54-Math.min(3,Math.log2(1+item.hits)*.47)-Math.min(close,2)*.67
      if(score<best){best=score;pick=i}
    }
    const {item}=choices.splice(pick,1)[0]
    marked.add(item.id)
    item.priority=Math.min(item.priority??Infinity, order/(rank<10?2:1)+rank/100)
  }
}

function encode(hgt,bx,by) {
  const n=side+1,len=n*n
  const raw=Buffer.alloc(2*len)
  const values=new Int16Array(len)
  for(let y=0;y<n;y++)for(let x=0;x<n;x++) {
    const pos=((by*side+y)*3601+bx*side+x)*2
    const z=hgt.readInt16BE(pos)
    if(z < -400 || z > 9000)return null
    const i=y*n+x
    values[i]=z
    const d=z-(x?values[i-1]:0)-(y?values[i-n]:0)+(x&&y?values[i-n-1]:0)
    const sym=(d<<1)^(d>>31)
    raw[i]=sym&255
    raw[i+len]=sym>>>8
  }
  const data=zlib.deflateSync(raw,{level:9})
  assert.ok(zlib.inflateSync(data).equals(raw))
  return data
}
const available=[...needed.values()].filter(item=>item.priority!==undefined)
for(const [key,{name,digest}] of files) {
  const gz=fs.readFileSync(dir+name)
  assert.equal(hash(gz),digest)
  const hgt=zlib.gunzipSync(gz,{maxOutputLength:3601*3601*2})
  assert.equal(hgt.length,3601*3601*2)
  for(const item of available)
    if(Math.floor(item.y/per)*360+Math.floor(item.x/per)===key)
      item.data=encode(hgt,item.x%per,item.y%per)
}
const tiles=[]
let total=12
for(const item of available.sort((a,b)=>a.priority-b.priority||a.id-b.id)) {
  if(!item.data || total+item.data.length+8>budget)continue
  total+=item.data.length+8
  tiles.push(item)
}
const ids = new Set(tiles.map(x=>x.id))
for(const site of centres)
  assert.ok(ids.has(Math.floor(site.y)*cols+Math.floor(site.x)),"Missing "+site.name)
const index=Buffer.alloc(12+8*tiles.length)
index.write("HDC1")
index.writeUInt32BE(tiles.length,4)
let pos=index.length
for(const [i,item] of tiles.sort((a,b)=>a.id-b.id).entries()){
  index.writeUInt32BE(item.id,8+8*i)
  index.writeUInt32BE(pos,12+8*i)
  pos+=item.data.length
}
index.writeUInt32BE(pos,index.length-4)
const out=Buffer.concat([index,...tiles.map(t=>t.data)])
assert.equal(out.length,total)
fs.writeFileSync("mapdata/corridors.bin.tmp",out)
fs.renameSync("mapdata/corridors.bin.tmp","mapdata/corridors.bin")
console.log({summits:list.length,tiles:tiles.length,withMarkers:tiles.filter(t=>t.hits).length,
  cells:side*side*tiles.length,bytes:total,sha256:hash(out)})
