// Independent consistency check for the pinned national source and the Mapsforge
// stream inside the archive. Run after compact-map.mjs from the project directory.
import fs from "node:fs"
import {createHash} from "node:crypto"
import assert from "node:assert/strict"

const national = "mapdata/indonesia.map", compact = "mapdata/haula-national.map"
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
const isRoad=names.map(s=>s.startsWith("highway="))
const isPath=names.map(s=>/^highway=(path|track|steps|footway|bridleway)$/.test(s))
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
      if (start>=end || end-start>data.length) throw Error("wrong block "+k)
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
  let dropped=0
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
      // Surviving records must match the original bytes in their original order.
      if(left && b.cursor+bytes<=b.end &&
         a.data.compare(b.data,b.cursor,b.cursor+bytes,a.cursor,end)===0){
        let road=false,path=false
        for(let j=0;j<n;j++) {
          const id=uint(a.data)
          if(isRoad[id]) road=true
          if(isPath[id]) path=true
        }
        if(road) roads++
        if(path) paths++
        retained++
        b.cursor+=bytes
        left--
      } else {
        let generic=false,skip=0
        for(let j=0;j<n;j++){
          const tag=names[uint(a.data)]
          if(tag==="building=yes" || tag==="building=house" || tag==="building=residential") generic=true
          else if(!/^(area=yes|roof:.*|building:.*|height=.*|min_height=.*|id=.*)$/.test(tag))
            throw Error("Unexpected removal "+tag)
          if(tag.includes("=%")) skip+=({b:1,h:2,f:4,i:4})[tag.at(-1)]
        }
        if(!generic || !Number.isInteger(skip) || (a.data[at+skip]&224)) throw Error("Identified building removed")
        dropped++
      }
      a.cursor=end
    }
    if(left) throw Error("New object or changed zoom at "+k)
  }
  if(dropped) edited++
  if(dropped>0 && dropped<=20) throw Error("Sparse block changed")
  removed+=dropped
  if(a.cursor!==a.end || b.cursor!==b.end) throw Error("Block offset mismatch "+k)
}
assert.equal(a.sum.digest("hex"),fs.readFileSync("scripts/indonesia.sha256","utf8").trim().toLowerCase())
assert.equal(b.sum.digest("hex"),"85ec9e46d6fbf5cdf690fcc9298cc0164d469e92c9dd0bce4fd59986d9db8269")
fs.closeSync(a.fd);fs.closeSync(b.fd)
console.log({entries,edited,retained,removed,roads,paths,pois})
