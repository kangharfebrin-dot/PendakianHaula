// Independent consistency check for the pinned national source and the Mapsforge
// stream inside the archive. Run after trail-map.mjs from the project directory.
import fs from "node:fs"
import {createHash} from "node:crypto"
import assert from "node:assert/strict"

const previous=process.argv.includes("--compare-v2")
const national=previous ? "mapdata/haula-national.map" : "mapdata/indonesia.map"
const compact="mapdata/haula-trail.map"
const base = 39634987, headerEnd = 7722, entries = 1899366, water = 2 ** 39
const rawSource = Buffer.alloc(headerEnd)
const f = fs.openSync(national,"r")
assert.equal(fs.readSync(f,rawSource),headerEnd)
fs.closeSync(f)
let at = 62
function uint(b) {
  let n=b[at++]
  if (n<128) return n
  let result=n&127, shift=7
  while(n&128) {
    n=b[at++]
    result+=(n&127)<<shift
    shift+=7
    if(shift>35) throw Error("invalid integer")
  }
  return result
}
function str() {
  const n=uint(rawSource)
  const s=rawSource.toString("utf8",at,at+n)
  at+=n
  return s
}
assert.equal(str(),"Mercator")
assert.equal(rawSource[at++],124)
at+=9
str();str();str()
function tags() {
  const n=rawSource.readUInt16BE(at)
  at+=2
  return Array.from({length:n},str)
}
tags()
const names=tags()
const landmarkTags=new Set(("tourism=camp_site tourism=alpine_hut tourism=picnic_site tourism=viewpoint "+
  "tourism=wilderness_hut building=hut building=cabin building=shelter amenity=shelter amenity=drinking_water "+
  "amenity=hospital amenity=police amenity=pharmacy amenity=toilets natural=scree natural=fell natural=spring "+
  "natural=cave_entrance waterway=dam").split(" "))
const isLandmark=names.map(tag=>landmarkTags.has(tag))
const isStream=names.map(tag=>tag==="waterway=stream")
const isAccess=names.map(tag=>["highway=residential","highway=service","highway=living_street"].includes(tag))
const isBridge=names.map(tag=>tag==="bridge=yes")
let landmarks=0,streams=0,approaches=0,bridges=0,improved=0
const isRoad=names.map(s=>s.startsWith("highway="))
const isPath=names.map(s=>/^highway=(path|track|steps|footway|bridleway)$/.test(s))
const walking = new Set(["path","track","footway","bridleway","steps","cycleway","pedestrian","via_ferrata"])
const protect=names.map(s=>{
  const [key,value]=s.split("=")
  return key==="highway"&&walking.has(value) ||
    ["sac_scale","trail_visibility","foot","hiking","mountain_pass"].includes(key) ||
    key==="route"&&["foot","hiking","walking"].includes(value) || s==="sport=climbing"
})
const variable=names.map(s=>s.includes("=%")?({b:1,h:2,f:4,i:4})[s.at(-1)]:0)
let protectedWays=0,parts=0,lines=0,vertices=0
// The Android reader emits one Way per data block, not per stored record.
// Count both, independently of the grid projection, to audit the full reader.
function countGeometry(data, feature, end) {
  at=feature
  const flags=data[at++]
  for (const bit of [128,64,32]) if(flags&bit) {
    const n=uint(data)
    at+=n
  }
  // Signed coordinate offsets have the same byte lengths as unsigned VLQs.
  if(flags&16){uint(data);uint(data)}
  const groups=flags&8?uint(data):1
  parts+=groups
  for(let i=0;i<groups;i++) {
    const l=uint(data)
    lines+=l
    for(let j=0;j<l;j++) {
      const count=uint(data)
      vertices+=count
      for(let n=0;n<count;n++){uint(data);uint(data)}
    }
  }
  if(at!==end)throw Error("Geometry length mismatch")
}
function readMap(path) {
  const fd=fs.openSync(path,"r")
  const prefix=Buffer.alloc(base), index=Buffer.alloc(entries*5), data=Buffer.alloc(4194304)
  assert.equal(fs.readSync(fd,prefix),prefix.length)
  assert.equal(fs.readSync(fd,index),index.length)
  assert.equal(fs.fstatSync(fd).size,Number(prefix.readBigUInt64BE(28)))
  const size=fs.fstatSync(fd).size-base
  const sum=createHash("sha256").update(prefix).update(index)
  let low=-data.length, start=index.length
  const w=new Uint32Array(10),p=new Uint32Array(10)
  return {prefix,index,w,p,data,fd,sum,
    block(k) {
      const end=k===entries-1?size:index.readUIntBE(5*(k+1),5)%water
      if(start===end){
        w.fill(0);p.fill(0)
        this.cursor=0;this.poi=0;this.end=0
        return
      }
      if (start>end || end-start>data.length) throw Error("wrong block "+k)
      if (end>low+data.length) {
        low=start
        const len=Math.min(data.length,size-start)
        if(fs.readSync(fd,data,0,len,base+start)!==len) throw Error("truncated source")
      }
      sum.update(data.subarray(start-low,end-low))
      at=start-low
      start=end
      this.end=end-low
      for(let z=0;z<10;z++) {p[z]=uint(data);w[z]=uint(data)}
      const bytes=uint(data)
      this.poi=at;this.cursor=at+bytes
    }}
}
const a=readMap(national),b=readMap(compact)
for (const [begin,end] of [[0,28],[36,headerEnd-8],[headerEnd,base]]) {
  assert.ok(a.prefix.subarray(begin,end).equals(b.prefix.subarray(begin,end)))
}
let removed=0,roads=0,paths=0,pois=0,retained=0,edited=0
for(let k=0;k<entries;k++) {
  a.block(k);b.block(k)
  if ((a.index[k*5]^b.index[k*5])&128) throw Error("water flag "+k)
  if (a.cursor-a.poi!==b.cursor-b.poi ||
      a.data.compare(b.data,b.poi,b.cursor,a.poi,a.cursor)!==0) throw Error("POI mismatch "+k)
  let dropped=0,added=false
  for(let z=0;z<10;z++){
    if(a.p[z]!==b.p[z]) throw Error("POI zoom "+k)
    pois+=a.p[z]
    let left=b.w[z]
    for(let i=0;i<a.w[z];i++) {
      at=a.cursor
      const len=uint(a.data)
      const end=at+len
      at+=2
      const n=a.data[at++]&15
      const bytes=end-a.cursor
      let road=false,path=false,mustKeep=false,extra=0,landmark=false,stream=false,access=false,bridge=false
      for(let j=0;j<n;j++) {
        const id=uint(a.data)
        if(isRoad[id]) road=true
        if(isPath[id]) path=true
        if(protect[id]) mustKeep=true
        landmark ||= isLandmark[id]
        stream ||= isStream[id]
        access ||= isAccess[id]
        bridge ||= isBridge[id]
        extra+=variable[id]
      }
      at+=extra
      if(!Number.isInteger(at)||at>=end) throw Error("Tag table error")
      const feature=at
      if(road && !mustKeep && (a.data[at]&128)){
        at++
        const chars=uint(a.data)
        const label=a.data.toString("utf8",at,at+chars)
        mustKeep=/\b(pendakian|pendaki|base\s*camp|trekking|treking|hiking|trail|setapak|jalur gunung|jalur puncak)\b/i.test(label)
      }
      if(left && b.cursor+bytes<=b.end &&
         a.data.compare(b.data,b.cursor,b.cursor+bytes,a.cursor,end)===0){
        if(road) roads++
        if(path) paths++
        if(mustKeep) {
          protectedWays++
          countGeometry(a.data,feature,end)
        } else if(landmark) {
          landmarks++
        } else {
          if(stream) streams++
          else if(access) approaches++
          else throw Error("Unexpected object at block "+k)
          if(bridge) bridges++
          added=true
        }
        retained++
        b.cursor+=bytes
        left--
      } else {
        if(mustKeep||landmark)throw Error("Path or landmark missing or altered at block "+k+", zoom "+(z+12))
        dropped++
      }
      a.cursor=end
    }
    if(left) throw Error("New object or changed zoom at "+k)
  }
  if(added) improved++
  if(dropped) edited++
  removed+=dropped
  if(a.cursor!==a.end || b.cursor!==b.end) throw Error("Block offset mismatch "+k)
}
assert.equal(a.sum.digest("hex"),previous?"85ec9e46d6fbf5cdf690fcc9298cc0164d469e92c9dd0bce4fd59986d9db8269":fs.readFileSync("scripts/indonesia.sha256","utf8").trim().toLowerCase())
assert.equal(b.sum.digest("hex"),"6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80")
fs.closeSync(a.fd);fs.closeSync(b.fd)
assert.equal(paths,530377)
assert.equal(pois,602554)
assert.equal(protectedWays,536312)
assert.equal(parts,548249)
assert.equal(lines,548676)
assert.equal(vertices,7577795)
assert.deepEqual({landmarks,streams,approaches,bridges,improved},
  {landmarks:9563,streams:37676,approaches:43602,bridges:742,improved:7606})
console.log({landmarks,streams,approaches,bridges,improved})
console.log({national,entries,retained,roads,paths,protectedWays,parts,lines,vertices,pois})
