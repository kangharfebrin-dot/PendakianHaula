// Choose complete Mapsforge z14 blocks, never truncate individual geometries.
// The national path / landmark / POI selection in trail-map is independent
// and never consults these masks. All coordinates come from bundled indexes.
import fs from "node:fs"
import assert from "node:assert/strict"

const toX = lon => (lon + 180) * 16384 / 360
const toY = lat => (1 - Math.asinh(Math.tan(lat*Math.PI/180))/Math.PI) * 8192
const rows = file => fs.readFileSync(file, "utf8").trim().split(/\r?\n/).map(s => s.split("\t"))
export const STREAM = 1
export const ACCESS = 2

export function localDetail(header, blocks) {
  const left = Math.floor(toX(header.readInt32BE(48)/1e6))
  const top = Math.floor(toY(header.readInt32BE(52)/1e6))
  const cols = Math.floor(toX(header.readInt32BE(56)/1e6)) - left + 1
  const height = Math.floor(toY(header.readInt32BE(44)/1e6)) - top + 1
  assert.equal(blocks, cols*height)
  const flags = new Uint8Array(blocks)
  function add(x, y, kind) {
    x = Math.floor(x) - left
    y = Math.floor(y) - top
    if (x >= 0 && x < cols && y >= 0 && y < height) flags[y*cols+x] |= kind
  }
  const mountains = rows("scripts/detail.tsv")
  assert.equal(mountains.length, 220)
  for (const [lat, lon] of mountains) {
    const x = toX(+lon), y = toY(+lat)
    // Keep the same high-resolution footprints as the z12 elevation grid.
    for (let i=Math.floor(x/4-.65)*4; i<(Math.floor(x/4+.65)+1)*4; i++)
      for (let j=Math.floor(y/4-.65)*4; j<(Math.floor(y/4+.65)+1)*4; j++) add(i,j,STREAM)
    // Include the smaller approach roads that are missing at zoom 11.
    for (let dx=-1; dx<=1; dx++) for (let dy=-1; dy<=1; dy++) add(x+dx,y+dy,ACCESS)
  }
  for (const [,,lat,lon,elevation] of rows("app/src/main/assets/peaks.tsv")) {
    if (elevation) add(toX(+lon),toY(+lat),STREAM)
  }
  for (const [kind,lat,lon] of rows("app/src/main/assets/spots.tsv")) {
    const access = ["Basecamp","Pos","Kemah"].includes(kind)
    add(toX(+lon),toY(+lat),access ? ACCESS | STREAM : STREAM)
  }
  return flags
}
