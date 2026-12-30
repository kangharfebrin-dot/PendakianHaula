// Independent comparison of the two signed releases’ seekable Mapsforge assets.
// The caller supplies assets/indonesia.map from 3.0.0 through 3.4.0 and optionally the target file.
// These hashes also match the unmodified copies staged by the respective builds.
import fs from "node:fs"
import zlib from "node:zlib"
import assert from "node:assert/strict"
import {createHash} from "node:crypto"

const [before,after = "app/src/compact/assets/indonesia.map"] = process.argv.slice(2)
assert.ok(before, "Usage: node scripts/compare-trails.mjs <baseline/indonesia.map> [target/indonesia.map]")
const header = 7722, base = 39634987, blocks = 1899366
const hash = bytes => createHash("sha256").update(bytes).digest("hex")

function unpack(path, packedHash, rawHash) {
  const input = fs.readFileSync(path)
  assert.equal(hash(input),packedHash)
  assert.equal(input.toString("ascii",0,4),"HMP1")
  const step = input.readUInt32BE(4)
  const len = input.readUInt32BE(8)
  const n = Math.ceil(len/step)
  assert.equal(step,(packedHash === latest || packedHash === v340) ? 131072 : 65536)
  assert.equal(input.readUInt32BE(12),12+(n+1)*4)
  assert.equal(input.readUInt32BE(12+n*4),input.length)
  const data = Buffer.alloc(len)
  for (let i=0; i<n; i++) {
    const start = input.readUInt32BE(12+i*4), end = input.readUInt32BE(16+i*4)
    const page = zlib.inflateSync(input.subarray(start,end),{maxOutputLength:step})
    assert.equal(page.length,Math.min(step,len-i*step))
    page.copy(data,i*step)
  }
  assert.equal(hash(data),rawHash)
  assert.equal(Number(data.readBigUInt64BE(28)),data.length)
  assert.equal(Number(data.readBigUInt64BE(header-8)),data.length-base)
  return data
}
const earlier = "ecdc9fdf689ea089729780cb1bbfa0cbd4b0de5ea49e5d599f49394964a6e923"
const previous = "0d03cbe4eea427066be34f6f78f570f2db05557ee9cd9bf38dce0df8ba2ec037"
const latest = "688ef862d0bd7052a6cc86edc49e38ea3a7b332fb749e24f90f76166cd193c9f"
const v340 = "51c17c5d8ffad0ac5c3d6127460ed84538adf3ecfd3af92d94ab593c63371ab7"
const raw = "6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80"
const id = hash(fs.readFileSync(before))
assert.ok(id === earlier || id === previous || id === v340, "Expected 3.0.0–3.4.0 map")
const old = id !== earlier ? unpack(before,id,raw) :
  unpack(before,earlier,"0046efda936ed1c1635159d0edb16f0da1a3c16b1b1c0c6332cef92aa906b0ac")
const next = hash(fs.readFileSync(after))
assert.ok(next === latest || (next === v340 && id !== v340) || (next === previous && id === earlier),"Unexpected target map")
const current = unpack(after,next,raw)
if (id !== earlier) {
  assert.ok(old.equals(current),"New pack must preserve the entire logical map")
  console.log("Compared all",current.length,"uncompressed bytes identical,",hash(current))
  console.log("HMP1 bytes:",fs.statSync(before).size,"->",fs.statSync(after).size)
  process.exit(0)
}
// Omit the two sizes changed above. Compare all dictionaries and low zoom layers.
for (const [a,b] of [[0,28],[36,header-8],[header,base]])
  assert.ok(old.subarray(a,b).equals(current.subarray(a,b)))

class Reader {
  constructor(data) {
    this.data = data
    this.poi = new Uint32Array(10)
    this.way = new Uint32Array(10)
  }
  number() {
    let v = 0
    for (let mul=1;mul<=2**28;mul*=128) {
      if (this.at>=this.end) throw Error("Truncated record")
      const b = this.data[this.at++]
      v += (b & 127)*mul
      if (b<128) return v
    }
    throw Error("Invalid integer")
  }
  offset(i) {
    return i===blocks ? this.data.length : base+this.data.readUIntBE(base+5*i,5) % (2**39)
  }
  open(i) {
    this.at = this.offset(i)
    this.end = this.offset(i+1)
    if (this.at===this.end) {
      this.poi.fill(0)
      this.way.fill(0)
      return 0
    }
    for (let k=0;k<10;k++) {
      this.poi[k] = this.number()
      this.way[k] = this.number()
    }
    return this.number()
  }
  record() {
    const start = this.at
    const size = this.number()
    this.at += size
    assert.ok(this.at<=this.end)
    return this.data.subarray(start,this.at)
  }
}
const a = new Reader(old), b = new Reader(current)
const result={blocks,pois:0,unchangedWays:0,additionalWays:0,expandedBlocks:0}
for (let i=0;i<blocks;i++) {
  assert.equal((old[base+5*i]^current[base+5*i])&128,0)
  const poiBytes = a.open(i)
  assert.equal(poiBytes,b.open(i))
  if (a.end===a.at && b.end===b.at) continue
  assert.ok(old.subarray(a.at,a.at+poiBytes).equals(current.subarray(b.at,b.at+poiBytes)))
  a.at += poiBytes
  b.at += poiBytes
  let extra = 0
  for (let z=0;z<10;z++) {
    assert.equal(a.poi[z],b.poi[z])
    result.pois += a.poi[z]
    // All old records must remain a byte-identical, ordered subsequence of this exact zoom.
    let left = a.way[z]
    let next = left ? a.record() : null
    for (let j=0;j<b.way[z];j++) {
      const record = b.record()
      if (next && record.equals(next)) {
        result.unchangedWays++
        next = --left ? a.record() : null
      } else extra++
    }
    if (left) throw Error(`Missing previous geometry in block ${i}, z${z+12}`)
  }
  assert.equal(a.at,a.end)
  assert.equal(b.at,b.end)
  if (extra) result.expandedBlocks++
  result.additionalWays += extra
}
assert.deepEqual(result,{blocks,pois:602554,unchangedWays:545875,additionalWays:81278,expandedBlocks:7606})
console.log(result)
