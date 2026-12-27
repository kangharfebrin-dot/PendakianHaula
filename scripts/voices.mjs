// npm install --ignore-scripts --prefix .local/voice @echogarden/espeak-ng-emscripten@0.3.5
import init from "../.local/voice/node_modules/@echogarden/espeak-ng-emscripten/espeak-ng.js"
import fs from 'node:fs'
const dir="app/src/main/res/raw"
fs.mkdirSync(dir,{recursive:true})
const tts=new (await init()).eSpeakNGWorker()
if(tts.set_voice("id")!==0)throw Error("Indonesian voice missing")
tts.set_rate(148)
const rate=tts.get_samplerate()
for(const [key,text] of Object.entries({
  route:"Anda di luar jalur. Periksa peta dan kondisi medan.",
  gps:"Sinyal lokasi hilang. Periksa posisi.",
  battery:"Baterai menipis. Periksa sisa daya.",
  water:"Pengingat minum.",
  food:"Pengingat makan.",
  rest:"Pengingat istirahat.",
  turn:"Batas waktu kembali telah tiba. Periksa rencana pulang.",
  post:"Mendekati titik jalur. Periksa peta.",
  sample:"Haula. Peringatan suara aktif."
})){
 const parts=[]
 tts.synthesize(text,a=>{parts.push(Buffer.from(a.buffer,a.byteOffset,a.byteLength));return false})
 const bytes=Buffer.concat(parts)
 if(bytes.length<12000)throw Error(key)
 const h=Buffer.alloc(44)
 h.write("RIFF");h.writeUInt32LE(bytes.length+36,4);h.write("WAVEfmt ",8)
 h.writeUInt32LE(16,16);h.writeUInt16LE(1,20);h.writeUInt16LE(1,22)
 h.writeUInt32LE(rate,24);h.writeUInt32LE(rate*2,28);h.writeUInt16LE(2,32);h.writeUInt16LE(16,34)
 h.write("data",36);h.writeUInt32LE(bytes.length,40)
 fs.writeFileSync(dir+"/alert_"+key+".wav",Buffer.concat([h,bytes]))
}
