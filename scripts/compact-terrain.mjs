// Preserve the original tile grid and every integer elevation. Input is the HDEM
// file emitted by terrain.mjs. No terrain sampling or rounding occurs here.
import fs from "node:fs"
import zlib from "node:zlib"
import assert from "node:assert/strict"

const input = process.argv[2] ?? "mapdata/terrain-v1.bin"
// Legacy v2.1 reference only. Do not replace the current release assets.
const output = process.argv[3] ?? "mapdata/terrain-v2-1.bin"
const data = fs.readFileSync(input)
assert.equal(data.toString("ascii",0,4), "HDEM")
const count = data.readUInt32BE(4)
const header = Buffer.from(data.subarray(0, 8 + count * 12))
header.write("HDE2",0)
let offset = header.length
const fd = fs.openSync(output + ".tmp", "w")
const cells = 256 * 256
const symbols = Buffer.alloc(cells * 2)
const previous = new Int32Array(256)
const read = (a, i) => a[i] + ((a[i + cells] << 24) >> 16)

try {
  for (let k = 0; k < count; k++) {
    const slot = 8 + k * 12
    const pos = data.readUInt32BE(slot + 4)
    const length = data.readUInt32BE(slot + 8)
    const orig = zlib.inflateSync(data.subarray(pos, pos + length))
    assert.equal(orig.length, cells * 2)
    // HDEM stores horizontal deltas, resetting at each row. Store the
    // difference from the delta above and zigzag-encode signed residuals.
    for (let i = 0; i < cells; i++) {
      const delta = read(orig,i) - (i >= 256 ? read(orig,i-256) : 0)
      const n = (delta << 1) ^ (delta >> 31)
      if (n > 65535) throw new Error("Elevation delta overflow at tile " + k)
      symbols[i] = n & 255
      symbols[i+cells] = n >>> 8
    }
    const packed = zlib.deflateSync(symbols,{level:9})
    const actual = zlib.inflateSync(packed)
    previous.fill(0)
    for (let i = 0; i < cells; i++) {
      const n = actual[i] | (actual[i+cells] << 8)
      const diff = previous[i&255] += (n >>> 1) ^ -(n & 1)
      if (diff !== read(orig,i)) throw new Error("Mismatch at tile " + k + " sample " + i)
    }
    header.writeUInt32BE(offset,slot+4)
    header.writeUInt32BE(packed.length,slot+8)
    assert.equal(fs.writeSync(fd,packed,0,packed.length,offset),packed.length)
    offset += packed.length
    if ((k+1)%1000===0) console.log(k+1, "tiles,",offset,"bytes")
  }
  assert.equal(fs.writeSync(fd,header,0,header.length,0),header.length)
} finally { fs.closeSync(fd) }
fs.renameSync(output+".tmp", output)
console.log("Verified",count,"tiles,",count*cells,"samples,",offset,"bytes")
