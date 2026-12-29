// Development-only fixture with Mapsforge zoom groups 0-7 and 8-11.
// The release uses all zoom groups from the compact national archive.
const fs=require("node:fs")
const source=fs.openSync("mapdata/indonesia.map","r")
const header=Buffer.alloc(8192)
fs.readSync(source,header)
const end=header.readInt32BE(20)+24
if(header[end-58]!==3) throw Error("Unexpected Mapsforge header")
const size=Number(header.readBigInt64BE(end-16))
let data=Buffer.alloc(size)
if(fs.readSync(source,data,0,size,0)!==size)throw Error("Map download incomplete")
data.writeBigInt64BE(BigInt(size),28)
data[end-58]=2
data.writeInt32BE(end-24-19,20)
fs.mkdirSync('app/src/debug/assets',{recursive:true})
fs.writeFileSync('app/src/debug/assets/indonesia.map',data)
fs.closeSync(source)
