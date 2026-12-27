import fs from 'node:fs'
const output = 'app/src/main/'
for (let dir of ['res/font','assets/licenses']) fs.mkdirSync(output+dir,{recursive:true})
const font='https://raw.githubusercontent.com/google/fonts/main/ofl/plusjakartasans/'
for(let [path,url] of Object.entries({
  "res/font/jakarta.ttf":font+"PlusJakartaSans%5Bwght%5D.ttf",
  "assets/licenses/PlusJakartaSans.txt":font+"OFL.txt",
  "assets/licenses/Apache-2.0.txt":"https://raw.githubusercontent.com/spdx/license-list-data/main/text/Apache-2.0.txt",
  "assets/licenses/Terrain.txt":"https://raw.githubusercontent.com/tilezen/joerd/master/docs/attribution.md",
  "assets/licenses/Mapsforge.txt":"https://raw.githubusercontent.com/mapsforge/mapsforge/master/COPYING",
  "assets/licenses/LGPL.txt":"https://raw.githubusercontent.com/mapsforge/mapsforge/master/COPYING.LESSER",
  "assets/licenses/ODbL.txt":"https://raw.githubusercontent.com/spdx/license-list-data/main/text/ODbL-1.0.txt"
})){
  let r=await fetch(url)
  console.log(path,r.status)
  if(r.ok)fs.writeFileSync(output+path,Buffer.from(await r.arrayBuffer()))
  else process.exitCode=1
}
