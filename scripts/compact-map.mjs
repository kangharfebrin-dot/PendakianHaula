// Build a national walking map from the pinned Mapsforge v5 file. No geometry
// is reprojected or simplified. Preserve the complete low/mid zoom subfiles,
// every POI and every high zoom way except selected anonymous building outlines.
import fs from "node:fs"
import assert from "node:assert/strict"
import {createHash} from "node:crypto"
import zlib from "node:zlib"

const source = "mapdata/indonesia.map"
const intermediate = "mapdata/haula-national.map"
// Legacy v2.1 reference only. Do not replace the current release assets.
const target = "mapdata/indonesia-v2-1.map"
const sparseLimit = 20
const bufSize = 8 * 1024 * 1024
const waterFlag = 2 ** 39
const sha = createHash("sha256")
for await (const chunk of fs.createReadStream(source, {highWaterMark:bufSize})) sha.update(chunk)
assert.equal(sha.digest("hex"), fs.readFileSync("scripts/indonesia.sha256", "utf8").trim().toLowerCase(),
  "Use the verified national source. Recheck the tag table before changing editions.")
const fd = fs.openSync(source, "r")
const read = (size, pos) => {
  const buf = Buffer.alloc(size)
  assert.equal(fs.readSync(fd,buf,0,size,pos),size)
  return buf
}
const header = read(24+read(24,0).readUInt32BE(20),0)
assert.equal(header.toString("ascii",0,20),"mapsforge binary OSM")
assert.equal(header.readInt32BE(24),5)
let h = 62
function stringField() {
  let n=0, factor=1, part
  do {
    part=header[h++]
    n += (part & 127) * factor
    factor *= 128
  } while(part & 128)
  h += n
  return header.toString("utf8",h-n,h)
}
assert.equal(stringField(),"Mercator")
const flags=header[h++]
assert.equal(flags&128,0,"Debug maps are not supported")
if(flags&64) h+=8
if(flags&32) h++
for(const flag of [16,8,4]) if(flags&flag) stringField()
function tagTable(){
  const n=header.readUInt16BE(h)
  h+=2
  return Array.from({length:n},stringField)
}
tagTable() // POIs are copied as a single byte range
const ways=tagTable()
assert.equal(header[h++],3)
const last=h+2*19
assert.equal(last+19,header.length)
assert.deepEqual([...header.subarray(last,last+3)],[14,12,21])
const base=Number(header.readBigUInt64BE(last+3))
const size=Number(header.readBigUInt64BE(last+11))
assert.equal(base+size,fs.fstatSync(fd).size)

// The first pointer in this non-debug subfile is the byte length of its index.
const indexBytes=read(5,base).readUIntBE(0,5)%waterFlag
const count=indexBytes/5
assert.equal(count,1899366)
const index=read(indexBytes,base)
const generic=ways.map(s=>/^building=(yes|house|residential)$/.test(s))
const buildingOnly=ways.map((s,i)=>generic[i] || /^(building:|roof:|height=|min_height=|id=|area=)/.test(s))
// Mapsforge places typed values after all tag IDs and before the feature mask.
const width=ways.map(s=>{
  const type=s.split("=%")[1]
  if(!type) return 0
  assert.ok(["b","h","f","i"].includes(type))
  return type==="b"?1:type==="h"?2:4
})
const road=ways.map(s=>s.startsWith("highway="))
const trail=ways.map(s=>/^highway=(track|path|footway|bridleway|steps)$/.test(s))
const raw=Buffer.alloc(bufSize)
const output=Buffer.alloc(bufSize)
const perZoom=new Uint32Array(10)
const keepCount=new Uint32Array(10)
const poiCount=new Uint32Array(10)
let cursor=0, windowStart=-bufSize, used=0
function uint() {
  let n=raw[cursor++]
  if(n < 128) return n
  let value=n&127, shift=7
  while(n&128){
    n=raw[cursor++]
    value+=(n&127)<<shift
    shift+=7
    if(shift>35) throw Error("Invalid unsigned variable integer")
  }
  return value
}
function put(n) {
  while(n>=128) {output[used++]=128|(n&127);n>>>=7}
  output[used++]=n
}
function append(first,end) {
  raw.copy(output,used,first,end)
  used+=end-first
}
const stats={blocks:count,edited:0,pois:0,roads:0,paths:0,ways:0,omitted:0,sparseRetained:0}
let start=indexBytes, next=indexBytes
const out=fs.openSync(intermediate+".tmp","w+")
function flush() {
  assert.equal(fs.writeSync(out,output,0,used),used)
  used=0
}
try {
  const prefix=read(base,0)
  assert.equal(fs.writeSync(out,prefix),prefix.length)
  assert.equal(fs.writeSync(out,index),indexBytes)
  for(let k=0;k<count;k++){
    const stop=k+1===count?size:index.readUIntBE((k+1)*5,5)%waterFlag
    const water=(index[k*5]&128)!==0
    index.writeUIntBE(next+(water?waterFlag:0),k*5,5)
    if(start===stop) continue
    const length=stop-start
    if(length<0 || length>bufSize-256) throw Error("Bad block length "+k)
    if(stop>windowStart+raw.length) {
      windowStart=start
      const wanted=Math.min(raw.length,size-start)
      assert.equal(fs.readSync(fd,raw,0,wanted,base+start),wanted)
    }
    if(used+length+256>output.length) flush()
    const before=used
    cursor=start-windowStart
    for(let z=0;z<10;z++){
      poiCount[z]=uint()
      stats.pois+=poiCount[z]
      perZoom[z]=uint()
      keepCount[z]=perZoom[z]
      stats.ways+=perZoom[z]
    }
    const poiBytes=uint(), poiStart=cursor, wayStart=cursor+poiBytes
    cursor=wayStart
    // Accumulate ranges instead of re-encoding any retained way. Small
    // settlements and isolated buildings in sparse tiles remain intact.
    let retainedFrom=wayStart
    const ranges=[]
    for(let z=0;z<10;z++) for(let m=0;m<perZoom[z];m++) {
      const from=cursor
      const dataSize=uint()
      const end=cursor+dataSize
      cursor+=2 // tile mask
      let n=raw[cursor++]&15
      let isGeneric=false, canDrop=true, extra=0, isRoad=false, isTrail=false
      while(n-->0) {
        const id=uint()
        if(id>=ways.length) throw Error("Bad tag in block "+k)
        if(generic[id]) isGeneric=true
        if(!buildingOnly[id]) canDrop=false
        if(road[id]) isRoad=true
        if(trail[id]) isTrail=true
        extra+=width[id]
      }
      if(isRoad) stats.roads++
      if(isTrail) stats.paths++
      if(cursor+extra>=end) throw Error("Bad feature mask in block "+k)
      // Never remove names, house numbers, road refs or mixed-use features.
      if(isGeneric && canDrop && (raw[cursor+extra]&0xe0)===0) {
        ranges.push(retainedFrom,from)
        retainedFrom=end
        keepCount[z]--
      }
      cursor=end
    }
    if(cursor!==stop-windowStart) throw Error("Block end mismatch "+k)
    const candidates=ranges.length/2
    if(candidates<=sparseLimit) {
      stats.sparseRetained+=candidates
      append(start-windowStart,cursor)
    } else {
      stats.omitted+=candidates
      stats.edited++
      for(let z=0;z<10;z++){put(poiCount[z]);put(keepCount[z])}
      put(poiBytes)
      append(poiStart,wayStart)
      for(let n=0;n<ranges.length;n+=2) append(ranges[n],ranges[n+1])
      append(retainedFrom,cursor)
    }
    next+=used-before
    start=stop
  }
  flush()
  header.writeBigUInt64BE(BigInt(base+next),28)
  header.writeBigUInt64BE(BigInt(next),last+11)
  assert.equal(fs.writeSync(out,header,0,header.length,0),header.length)
  assert.equal(fs.writeSync(out,index,0,indexBytes,base),indexBytes)
  assert.equal(fs.fstatSync(out).size,base+next)
} finally {fs.closeSync(out);fs.closeSync(fd)}
fs.renameSync(intermediate+".tmp",intermediate)
console.log("High zoom records (with tile repetitions)",stats)
console.log("Virtual Mapsforge size",base+next)

// HMP1 is a seekable envelope. Each page is a separate zlib stream with its
// own checksum. Big endian header and absolute offsets include the final end.
const page=65536
const logical=base+next, pages=Math.ceil(logical/page)
const table=Buffer.alloc(12+4*(pages+1))
table.write("HMP1")
table.writeUInt32BE(page,4)
table.writeUInt32BE(logical,8)
const sourceMap=fs.openSync(intermediate,"r")
const dest=fs.openSync(target+".tmp","w")
let pos=table.length
const digest=createHash("sha256")
try {
  for(let i=0;i<pages;i++){
    const n=Math.min(logical-i*page,page)
    assert.equal(fs.readSync(sourceMap,raw,0,n,i*page),n)
    const bytes=raw.subarray(0,n)
    digest.update(bytes)
    const packed=zlib.deflateSync(bytes,{level:9})
    assert.ok(zlib.inflateSync(packed).equals(bytes))
    table.writeUInt32BE(pos,12+i*4)
    assert.equal(fs.writeSync(dest,packed,0,packed.length,pos),packed.length)
    pos+=packed.length
    if((i+1)%2000===0) console.log(i+1,"pages",pos,"bytes")
  }
  table.writeUInt32BE(pos,12+pages*4)
  assert.equal(fs.writeSync(dest,table,0,table.length,0),table.length)
} finally {fs.closeSync(dest);fs.closeSync(sourceMap)}
fs.renameSync(target+".tmp",target)
console.log("All pages verified",pages,"archive bytes",pos,"logical SHA-256",digest.digest("hex"))
