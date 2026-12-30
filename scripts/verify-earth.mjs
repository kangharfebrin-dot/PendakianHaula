// Offline release check. Works without the development cache, phone or Gradle.
import { readFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'

const blob = readFileSync(new URL('../app/src/main/assets/earth.bin', import.meta.url))
const local = name => readFileSync(new URL(name, import.meta.url), 'utf8')
const lock = local('trail.sha256').split(/\r?\n/).find(s => s.endsWith('  earth.bin'))
const hash = createHash('sha256').update(blob).digest('hex')
assert.equal(lock, hash + '  earth.bin')
assert.ok(blob.length <= 2_500_000)
const meta = JSON.parse(local('earth-scenes.json'))
const points = local('detail.tsv').trim().split(/\r?\n/).map(row => row.split('\t'))
const dates = new Set()
assert.equal(meta.length, 53)
let cursor = 0
const int = () => blob.readInt32BE((cursor += 4) - 4)
const real = () => blob.readDoubleBE((cursor += 8) - 8)
const same = (a,b) => assert.ok(Math.abs(a-b)<1e-9, [a,b])
assert.equal(int(),0x48454131)
assert.equal(int(),62)
const entries = []
for(let i=0; i<62; i++) {
    const id = int()
    const len = blob.readUInt16BE(cursor)
    cursor += 2
    const name = blob.toString('utf8',cursor,cursor+len)
    cursor += len
    const west = real(), south = real(), east = real(), north = real()
    const years = int(), flagged = int(), bytes = int()
    assert.ok(bytes > 100 && bytes < 1048576)
    let w=576, h=576
    if(i===0) {
        assert.deepEqual([id,name,west,south,east,north],[0,'Bumi',-180,-90,180,90])
        w=2048
        h=1024
    } else if(i<=8) {
        const x=92+13*((i-1)%4), y=i<=4?9:-2
        assert.deepEqual([id,name,west,south,east,north],[-i,'Indonesia',x,y-11,x+13,y])
        w=1144
        h=968
    } else {
        const source=meta[i-9]
        const [lat,lon,peak]=points[i-9]
        assert.equal(id,i-8)
        assert.deepEqual([id,name,+lat,+lon,11520,0],
            [source.id,source.name,source.lat,source.lon,source.sizeM,source.blank])
        assert.equal(peak,name)
        assert.equal(flagged,Math.round(source.gap*100))
        assert.ok(flagged<=100)
        assert.match(source.sha,/^[0-9a-f]{64}$/)
        const dy=5760/6371000*180/Math.PI
        const dx=dy/Math.cos(+lat*Math.PI/180)
        same(west,+lon-dx)
        same(east,+lon+dx)
        same(south,+lat-dy)
        same(north,+lat+dy)
        let mask=0
        for(const item of source.scenes) {
            const date=item.id.split('_')[2]
            assert.match(date,/^202[345]\d{4}$/)
            assert.ok(item.root.includes('/'+date.slice(0,4)+'/'))
            assert.ok(item.root.endsWith('/'+item.id+'/'))
            mask|=1<<(Number(date.slice(0,4))-2023)
            dates.add(item.id)
        }
        assert.ok(mask>0)
        assert.equal(mask,years)
    }
    entries.push({w,h,bytes})
}
assert.ok(cursor < 8192)
for(const {w,h,bytes} of entries) {
    const data=blob.subarray(cursor,cursor+bytes)
    assert.equal(data.length,bytes)
    assert.equal(data.readUInt16BE(0),0xffd8)
    assert.equal(data.readUInt16BE(bytes-2),0xffd9)
    let p=2
    while(data.readUInt16BE(p)!==0xffc0) {
        assert.equal(data[p],255)
        const size=data.readUInt16BE(p+2)
        assert.ok(size>=2 && p+size+4<bytes)
        p+=size+2
    }
    assert.equal(data.readUInt16BE(p+5),h)
    assert.equal(data.readUInt16BE(p+7),w)
    cursor+=bytes
}
assert.equal(cursor,blob.length)
assert.equal(dates.size,70)
console.log({images:entries.length,summits:meta.length,scenes:dates.size,bytes:blob.length,sha256:hash})
