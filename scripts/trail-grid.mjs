// Decode the original Mapsforge paths solely for DEM coverage. The output map
// retains the source VBE-S geometry and attributes byte-for-byte.
import fs from "node:fs"
import zlib from "node:zlib"

const scale=16384
const toY = lat => (1 - Math.asinh(Math.tan(lat*Math.PI/180))/Math.PI)*scale/2
const toX = lon => (lon+180)*scale/360
const yToLat = y => Math.atan(Math.sinh(Math.PI*(1-2*y/scale)))*180/Math.PI
const masks = new Map()
const dem = fs.openSync("mapdata/terrain-v1.bin","r")
const index=Buffer.alloc(1024*1024)
fs.readSync(dem,index)
fs.closeSync(dem)
const available=new Set(Array.from({length:index.readUInt32BE(4)},(_,i)=>index.readUInt32BE(i*12+8)))
const key = (z,x,y) => z*67108864 + x*8192 + y
let nodes = 0
function put(z,x,y) {
  const k = key(z,x>>8,y>>8)
  if(!available.has(k)) return
  let a = masks.get(k)
  if (!a) {
    a = Buffer.alloc(65536)
    masks.set(k,a)
  }
  a[((y&255)<<8)+(x&255)] = 1
}
// Propagate edge samples to adjacent tiles so even a short segment grazing
// the edge retains its original elevation neighbours on both sides.
function mark(z,x,y) {
  const dx=(x&255)===0?-1:(x&255)===255?1:0
  const dy=(y&255)===0?-1:(y&255)===255?1:0
  put(z,x,y)
  if(dx)put(z,x+dx,y)
  if(dy)put(z,x,y+dy)
  if(dx&&dy)put(z,x+dx,y+dy)
}
function raster(x,y,u,v) {
  // Coordinates here are normalized to the z12 DEM grid. The coarser and
  // finer grids use exactly the same Web Mercator origin.
  const steps = Math.max(1,Math.ceil(Math.max(Math.abs(u-x),Math.abs(v-y))*3))
  if(steps>500000) throw Error("Unexpected path segment")
  let px=-1,py=-1
  for(let i=0;i<=steps;i++){
    const xx=Math.floor(x+(u-x)*i/steps),yy=Math.floor(y+(v-y)*i/steps)
    if(xx===px && yy===py)continue
    mark(12,xx,yy)
    if((xx>>2)!==(px>>2)||(yy>>2)!==(py>>2)) mark(10,xx>>2,yy>>2)
    px=xx;py=yy
  }
}

export function geometryReader(header, buf, blocks) {
  const left = Math.floor(toX(header.readInt32BE(48)/1e6))
  const top = Math.floor(toY(header.readInt32BE(52)/1e6))
  const columns = Math.floor(toX(header.readInt32BE(56)/1e6))-left+1
  if(columns*(Math.floor(toY(header.readInt32BE(44)/1e6))-top+1)!==blocks) throw Error("Bad block grid")
  let ptr
  function get(signed=false){
    let shift=0,n=0,part
    do {
      part=buf[ptr++]
      if(shift>28 || part===undefined) throw Error("Bad coordinate")
      if(!(part&128) && signed) {
        n|=(part&63)<<shift
        return part&64?-n:n
      }
      n|=(part&127)<<shift
      shift+=7
    }while(part&128)
    return n
  }
  return (block, start, end) => {
    ptr=start
    const flags=buf[ptr++]
    for(const bit of [128,64,32]) if(flags&bit){const length=get();ptr+=length}
    if(flags&16){get(true);get(true)}
    const groups=flags&8?get():1
    const lat0=yToLat(top+Math.floor(block/columns)),lon0=(left+block%columns)*360/scale-180
    for(let k=0;k<groups;k++){
      const lines=get()
      for(let j=0;j<lines;j++){
        const count=get()
        let lat=lat0+get(true)/1e6,lon=lon0+get(true)/1e6,dy=0,dx=0
        let x=toX(lon)*64,y=toY(lat)*64
        nodes+=count
        for(let i=1;i<count;i++) {
          dy=get(true)+(flags&4?dy:0)
          dx=get(true)+(flags&4?dx:0)
          lat+=dy/1e6;lon+=dx/1e6
          const u=toX(lon)*64,v=toY(lat)*64
          raster(x,y,u,v)
          x=u;y=v
        }
      }
    }
    if(ptr!==end) throw Error("Path length mismatch in block "+block)
  }
}

export function saveMasks(path) {
  for (const [file,col] of [["peaks",2],["spots",1]]) {
    const rows=fs.readFileSync("app/src/main/assets/"+file+".tsv","utf8").trim().split(/\r?\n/)
    for(const row of rows) {
      const cols=row.split("\t")
      const y=toY(+cols[col])*64,x=toX(+cols[col+1])*64
      if(Number.isFinite(x+y))raster(x,y,x,y)
    }
  }
  const out=fs.openSync(path,"w")
  try {
    const row=Buffer.alloc(8)
    for(const [k,mask] of masks) {
      const packed=zlib.deflateSync(mask,{level:2})
      row.writeUInt32BE(k,0)
      row.writeUInt32BE(packed.length,4)
      fs.writeSync(out,row)
      fs.writeSync(out,packed)
    }
  } finally {fs.closeSync(out)}
  console.log("Source path vertices (including repetitions)",nodes,"grid masks",masks.size)
}

export function readMasks(path) {
  const buffer=fs.readFileSync(path)
  const result=new Map()
  let p=0
  while(p<buffer.length) {
    const id=buffer.readUInt32BE(p),n=buffer.readUInt32BE(p+4)
    p+=8
    result.set(id,buffer.subarray(p,p+n))
    p+=n
  }
  if(p!==buffer.length) throw Error("Mask index truncated")
  return result
}
