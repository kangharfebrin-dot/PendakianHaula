// HDE4 losslessly transcodes the *existing* HDE3 samples. No resampling,
// changes to the protected masks, or changes to the lattice per tile.
// One independent 32-bit arithmetic stream and CRC32 per random-access tile.
// Uses node:zlib.crc32 (Node >=22.2), no runtime codec or CLI to install.
import fs from "node:fs"
import zlib from "node:zlib"
import assert from "node:assert/strict"
import {createHash} from "node:crypto"

const data = fs.readFileSync("mapdata/trail-terrain.bin")
assert.equal(createHash("sha256").update(data).digest("hex"),
  "4f491ed907d28f51335c62c1b958c66ce008b02ba2d6c1d6ab4efeb1b2f50d13",
  "Expected the verified 3.0 elevation grid. Revalidate all tiles before updating.")
const target = "mapdata/terrain-compact.bin"
const p = new Uint16Array(2304)
const output = Buffer.alloc(1024*1024)
let hi, lo, pos

// The inclusive interval stays within uint32. The split is exact in JS
// because its intermediate product uses at most 48 significant bits.
function bit(ctx, b) {
  const prob = p[ctx]
  const split = lo + Math.floor((hi-lo)*prob/65536)
  if (!b) {
    p[ctx] = prob + ((65535-prob) >> 6)
    hi = split
  } else {
    p[ctx] = prob - (prob >> 6)
    lo = split + 1
  }
  while (((hi^lo) >>> 24) === 0) {
    output[pos++] = lo >>> 24
    hi = ((hi << 8) | 255) >>> 0
    lo = (lo << 8) >>> 0
  }
}

function number(ctx, value) {
  const n = value+1
  const k = 31-Math.clz32(n)
  const base = ctx*32
  for (let i=0; i<k; i++) bit(base+i, 1)
  bit(base+k, 0)
  for (let i=k-1; i>=0; i--) bit(1024+k*16+i, (n >>> i) & 1)
}

function encode(buf, step) {
  const mask = step === 1 ? 0 : 8192
  const size = (buf.length-mask) / 2
  const w = Math.ceil(255/step)+1
  assert.ok(step>=1 && step<=3 && Number.isInteger(size) && size>=w*w && size<=65536)
  lo = 0
  hi = 0xffffffff
  p.fill(32768)
  output[0] = step
  output.writeUInt16BE(size-1, 1)
  pos = 3
  let last = 0
  for (let i=0; i<size; i++) {
    // Nearby residuals tend to have similar magnitudes. Only reference
    // already decoded bytes, including on an edge of the regular lattice.
    const at = mask+i
    const n = buf[at]+256*buf[at+size]
    if (i >= w*w) {
      number(14+Math.min(12, 31-Math.clz32(1+last+buf[at-2]+buf[at-3])), n)
    } else if (i<w || i%w===0) {
      number(12, n)
    } else {
      const estimate = 1+last+buf[at-w]+((buf[at-w-1]+buf[at-w+1])>>1)
      number(Math.min(11, 31-Math.clz32(estimate)), n)
    }
    last = n
  }
  // Most runs of 16 mask bits are empty or match the previous lattice row.
  // The fixed grid itself never has a correction bit.
  for (let i=0; i<mask; i+=2) {
    const n = buf.readUInt16LE(i)
    const above = i<step*32 ? 0 : buf.readUInt16LE(i-step*32)
    const left = i<2 ? 0 : buf.readUInt16LE(i-2)
    const ctx = 2000+(left?1:0)+(above?2:0)
    bit(ctx, n?1:0)
    if (!n) continue
    bit(ctx+4, n===above?1:0)
    if (n===above) continue
    const up = i<32 ? 0 : buf.readUInt16LE(i-32)
    const y = i>>5, lattice = y===255 || y%step===0
    for (let j=0; j<16; j++) {
      const x = ((i<<3)&255)+j
      if (lattice && (x===255 || x%step===0)) {
        assert.equal((n>>j)&1, 0)
        continue
      }
      const prefix = ((n<<16|left) >>> (13+j))&7
      const id = 2100+prefix+((above>>j&1)<<3)+((up>>j&1)<<4)+((above>>(j+1)&1)<<5)
      bit(id, n>>j&1)
    }
  }
  output.writeUInt32BE(lo, pos)
  pos += 4
  output.writeUInt32BE(zlib.crc32(output.subarray(0,pos)),pos)
  return pos+4
}

const count = data.readUInt32BE(4)
const header = Buffer.from(data.subarray(0,8+12*count))
header.write("HDE4",0)
const fd = fs.openSync(target+".tmp", "w")
let total = header.length, largest = 0
try {
  for (let j=0; j<count; j++) {
    const k=8+12*j, start=data.readUInt32BE(k+4), len=data.readUInt32BE(k+8)
    const raw = zlib.inflateSync(data.subarray(start+1,start+len))
    const bytes = encode(raw, data[start])
    header.writeUInt32BE(total,k+4)
    header.writeUInt32BE(bytes,k+8)
    assert.equal(fs.writeSync(fd,output,0,bytes,total),bytes)
    largest = Math.max(largest,bytes)
    total += bytes
  }
  assert.equal(fs.writeSync(fd,header,0,header.length,0),header.length)
} finally { fs.closeSync(fd) }
fs.renameSync(target+".tmp",target)
console.log({tiles:count, bytes:total, saved:data.length-total, largest})
