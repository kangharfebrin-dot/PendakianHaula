// Recompress the existing zlib pages with the installed Android SDK's zipalign.
// The app still reads HMP1 directly. No external ZIP library or runtime changes.
import fs from "node:fs"
import zlib from "node:zlib"
import path from "node:path"
import {execFileSync} from "node:child_process"
import assert from "node:assert/strict"
import {createHash} from "node:crypto"

const hash = bytes => createHash("sha256").update(bytes).digest("hex")
const input = fs.readFileSync("mapdata/trail-packed.map")
assert.equal(hash(input), "51c17c5d8ffad0ac5c3d6127460ed84538adf3ecfd3af92d94ab593c63371ab7")
const sdk = process.env.ANDROID_HOME || process.env.ANDROID_SDK_ROOT
assert.ok(sdk, "Set ANDROID_HOME to the existing Android SDK")
const align = path.join(sdk,"build-tools","36.0.0",process.platform==="win32"?"zipalign.exe":"zipalign")
const dest = "mapdata/trail-small.map"
const page = input.readUInt32BE(4)
const length = input.readUInt32BE(8)
const count = Math.ceil(length/page)
const header = Buffer.from(input.subarray(0,12+(count+1)*4))
const offset = i => input.readUInt32BE(12+i*4)
const digest = createHash("sha256")
const directory = fs.mkdtempSync("mapdata/packing-")
const before = path.join(directory,"pages.zip")
const after = path.join(directory,"aligned.zip")
const chunks = [header]
let total = header.length
try {
  // Bounded batches. ZIP entries contain raw DEFLATE without zlib framing.
  for(let start=0;start<count;start+=48) {
    const entries=[],central=[],pages=[]
    let localSize=0,centralSize=0
    for(let i=start;i<Math.min(count,start+48);i++) {
      const packed=input.subarray(offset(i),offset(i+1))
      const raw=zlib.inflateSync(packed,{maxOutputLength:page})
      assert.equal(raw.length,Math.min(page,length-i*page))
      digest.update(raw)
      const data=packed.subarray(2,-4)
      const name=Buffer.from("p"+i)
      const local=Buffer.alloc(30)
      local.writeUInt32LE(0x04034b50)
      local.writeUInt16LE(20,4)
      local.writeUInt16LE(8,8)
      local.writeUInt16LE(33,12)
      local.writeUInt32LE(zlib.crc32(raw),14)
      local.writeUInt32LE(data.length,18)
      local.writeUInt32LE(raw.length,22)
      local.writeUInt16LE(name.length,26)
      const dir=Buffer.alloc(46)
      dir.writeUInt32LE(0x02014b50)
      dir.writeUInt16LE(20,4)
      local.copy(dir,6,4,30)
      dir.writeUInt32LE(localSize,42)
      entries.push(local,name,data)
      central.push(dir,name)
      localSize+=local.length+name.length+data.length
      centralSize+=dir.length+name.length
      pages.push({i,name,packed,raw})
    }
    const end=Buffer.alloc(22)
    end.writeUInt32LE(0x06054b50)
    end.writeUInt16LE(pages.length,8)
    end.writeUInt16LE(pages.length,10)
    end.writeUInt32LE(centralSize,12)
    end.writeUInt32LE(localSize,16)
    fs.writeFileSync(before,Buffer.concat([...entries,...central,end]))
    execFileSync(align,["-f","-z","4",before,after],{windowsHide:true})
    const output=fs.readFileSync(after)
    let at=0
    for(const {i,name,packed,raw} of pages) {
      assert.equal(output.readUInt32LE(at),0x04034b50)
      assert.equal(output.readUInt16LE(at+8),8)
      assert.equal(output.readUInt16LE(at+26),name.length)
      assert.ok(output.subarray(at+30,at+30+name.length).equals(name))
      const from=at+30+name.length+output.readUInt16LE(at+28)
      at=from+output.readUInt32LE(at+18)
      const candidate=Buffer.concat([packed.subarray(0,2),output.subarray(from,at),packed.subarray(-4)])
      assert.ok(zlib.inflateSync(candidate,{maxOutputLength:page}).equals(raw))
      const best=candidate.length < packed.length ? candidate : packed
      header.writeUInt32BE(total,12+i*4)
      chunks.push(best)
      total+=best.length
    }
    console.log(start+pages.length,"/",count,"saved",offset(start+pages.length)-total)
  }
  header.writeUInt32BE(total,12+count*4)
  assert.equal(digest.digest("hex"),"6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80")
  const result=Buffer.concat(chunks)
  assert.equal(result.length,total)
  fs.writeFileSync(dest+".tmp",result)
  fs.renameSync(dest+".tmp",dest)
  console.log(total,hash(result))
} finally {
  for(const file of [before,after]) if(fs.existsSync(file)) fs.unlinkSync(file)
  fs.rmdirSync(directory)
}
