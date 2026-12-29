// HDE3. Use an exact base lattice per tile and add exact source residuals
// around ways, peaks and outdoor POIs. Only distant, non-grid cells interpolate.
import fs from "node:fs"
import zlib from "node:zlib"
import assert from "node:assert/strict"
import {readMasks} from "./trail-grid.mjs"

const masks=readMasks("mapdata/trail-mask.bin")
const original=fs.readFileSync("mapdata/terrain-v1.bin")
assert.equal(original.toString("ascii",0,4),"HDEM")
const count=original.readUInt32BE(4)
const header=Buffer.from(original.subarray(0,8+count*12))
const target="mapdata/trail-terrain.bin"
const N=65536
const source=new Int16Array(N), protectedArea=new Uint8Array(N)
const scratch=new Uint8Array(N)
const plane=Buffer.alloc(N*2+8192)
const code=new Uint16Array(N)
const grid=new Int16Array(N)
const div=Math.floor

function readTile(j){
  const k=j*12+8, p=original.readUInt32BE(k+4), n=original.readUInt32BE(k+8)
  const raw=zlib.inflateSync(original.subarray(p,p+n))
  assert.equal(raw.length,2*N)
  let height=0
  for(let i=0;i<N;i++) {
    if(!(i&255))height=0
    height+=raw[i]+(raw[i+N]<<24>>16)
    source[i]=height
  }
  return original.readUInt32BE(k)
}

// A footprint on a DEM tile is expanded in both directions. The minimum
// radius of 2 includes the four pixels used by bilinear elevation lookup.
function expand(id,r) {
  protectedArea.fill(0)
  if(!masks.has(id))return 0
  const path=zlib.inflateSync(masks.get(id))
  assert.equal(path.length,N)
  scratch.fill(0)
  for(let i=0;i<N;i++)if(path[i]){
    const x=i&255
    scratch.fill(1,i-Math.min(x,r),i+Math.min(255-x,r)+1)
  }
  for(let i=0;i<N;i++)if(scratch[i]){
    const y=i>>8
    for(let a=Math.max(0,y-r);a<=Math.min(255,y+r);a++)protectedArea[a*256+(i&255)]=1
  }
  let n=0
  for(let i=0;i<N;i++)n+=protectedArea[i]
  return n
}

function symbol(v){
  const n=(v<<1)^(v>>31)
  if(n>65535)throw Error("Elevation overflow")
  return n
}
function encode(step,level,tolerance){
  // Grid includes the last column/row, even when step does not divide 255.
  const edge=Math.ceil(255/step)
  let n=0
  for(let y=0;y<=edge;y++)for(let x=0;x<=edge;x++) {
    const u=Math.min(255,x*step),v=Math.min(255,y*step)
    const a=(x-1)*step,b=(y-1)*step
    const i=v*256+u
    const d=source[i]-(x?source[v*256+a]:0)-(y?source[b*256+u]:0)+(x&&y?source[b*256+a]:0)
    code[n++]=symbol(d)
    grid[i]=source[i]
  }
  const planeBytes=step===1?0:8192
  plane.fill(0,0,planeBytes)
  if(step!==1)for(let y=0;y<256;y++){
    const b=div(y/step)*step, bottom=Math.min(255,b+step)
    for(let x=0;x<256;x++) {
      if((y===255||y%step===0)&&(x===255||x%step===0)) continue
      const i=y*256+x
      const a=div(x/step)*step,right=Math.min(255,a+step)
      const t=Math.max(1,bottom-b),s=Math.max(1,right-a)
      const dx=x-a,dy=y-b
      const topVal=grid[b*256+a]*(s-dx)+grid[b*256+right]*dx
      const bottomVal=grid[bottom*256+a]*(s-dx)+grid[bottom*256+right]*dx
      const estimate=div((topVal*(t-dy)+bottomVal*dy+((s*t)>>1))/(s*t))
      if(protectedArea[i] || Math.abs(estimate-source[i])>tolerance){
        plane[i>>3]|=1<<(i&7)
        const predicted=(x?grid[i-1]:0)+(y?grid[i-256]:0)-(x&&y?grid[i-257]:0)
        code[n++]=symbol(source[i]-predicted)
        grid[i]=source[i]
      } else grid[i]=estimate
    }
  }
  for(let i=0;i<n;i++){
    plane[planeBytes+i]=code[i]&255
    plane[planeBytes+n+i]=code[i]>>8
  }
  const packed=zlib.deflateSync(plane.subarray(0,planeBytes+n*2),{level})
  return {packed,n}
}

function option(step,tolerance) {
  const {packed,n}=encode(step,8,tolerance)
  let error=0, maximum=0
  for(let i=0;i<N;i++){
    if(protectedArea[i] && grid[i]!==source[i]) throw Error("Trail changed")
    const v=Math.abs(source[i]-grid[i])
    error+=v*v
    maximum=Math.max(v,maximum)
  }
  return {step,packed,n,error,maximum}
}

// The minimum grid density is 3x the input interval for z10, 2x for z12.
// Reinvest the remaining bytes in denser tiles with rugged relief, especially
// where trails actually occur. No protected sample participates in this trade.
const budget=35900000
const tiles=[]
let bytes=header.length
header.write("HDE3",0)
for(let j=0;j<count;j++) {
  const id=readTile(j)
  const detail=(id>>>26)===12
  const exact=expand(id,detail?8:2)
  // Keep a direct correction on steep or irregular ground also outside
  // the trail mask if interpolation would move this sample by more than
  // 14 m (z12) or 45 m (z10) compared with the old DEM.
  const tolerance=detail?14:45
  const lo=option(detail?2:3,tolerance)
  const hi=option(detail?1:2,tolerance)
  const delta=hi.packed.length-lo.packed.length
  const priority=(lo.error-hi.error)*(detail?2:1)*(1+Math.min(1,exact/8000))/Math.max(1,delta)
  const chosen=delta<=0&&hi.error<=lo.error?hi:lo
  tiles.push({id,j,lo,hi,delta,priority,chosen,exact})
  bytes+=1+chosen.packed.length
  if(j%1000===999)console.log(j+1,"tiles",bytes,"bytes")
}
for(const tile of tiles.slice().sort((a,b)=>b.priority-a.priority||a.j-b.j)){
  if(tile.chosen===tile.lo && tile.priority>0 && tile.delta>0 && bytes+tile.delta<=budget) {
    tile.chosen=tile.hi
    bytes+=tile.delta
  }
}
assert.ok(bytes<=budget,"Terrain budget exceeded: "+bytes)
let pos=header.length,exactCount=0,stored=0,maxError=0
const counts={}
const fd=fs.openSync(target+".tmp","w")
try {
  for(const {id,j,chosen,exact} of tiles){
    const key=(id>>>26)+"/"+chosen.step
    counts[key]=(counts[key]||0)+1
    exactCount+=exact
    stored+=chosen.n
    maxError=Math.max(maxError,chosen.maximum)
    header.writeUInt32BE(pos,12+j*12)
    header.writeUInt32BE(chosen.packed.length+1,16+j*12)
    assert.equal(fs.writeSync(fd,Buffer.of(chosen.step),0,1,pos),1)
    assert.equal(fs.writeSync(fd,chosen.packed,0,chosen.packed.length,pos+1),chosen.packed.length)
    pos+=1+chosen.packed.length
  }
  assert.equal(bytes,pos)
  assert.equal(fs.writeSync(fd,header,0,header.length,0),header.length)
} finally {fs.closeSync(fd)}
fs.renameSync(target+".tmp",target)
console.log({counts,bytes,exactCount,stored,maxError})
