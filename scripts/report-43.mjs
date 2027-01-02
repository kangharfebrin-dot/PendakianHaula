// Build the local comparison from host simulations only. No network or packages.
import {readFileSync, readdirSync, writeFileSync, existsSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import {join} from 'node:path'
import {createHash} from 'node:crypto'
import assert from 'node:assert/strict'

const root=fileURLToPath(new URL('../',import.meta.url))
const file=(...p)=>join(root,...p)
const tests=file('app/build/test-results/testDebugUnitTest')
const pages=file('out/pratinjau-4.3.0')
const evidence=readFileSync(file('docs/tracking/status-4.3.0.md'),'utf8')
const esc=s=>s.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;')
const times=[],motion=[],oldTimes=[]
let peak=0
function measurements(xml,previous=false) {
    const series=/(Auto Map pose and draw|Eco Map pose and draw|Atlas tour|Atlas serial|Terrain rotation) CPU (?:([0-9]+) samples )?([0-9]+)x([0-9]+) (?:n=([0-9]+) )?median ([0-9.]+) ms P95 ([0-9.]+) ms P99 ([0-9.]+) ms(?: JVM peak ([0-9]+) MiB)?/g
    const labels={
        'Auto Map pose and draw':'Peta 2D · Otomatis',
        'Eco Map pose and draw':'Peta 2D · Hemat',
        'Terrain rotation':'Medan 3D · Putaran',
        'Atlas serial':'Medan bercitra · Satu pekerja',
        'Atlas tour':'Medan bercitra · Tur'
    }
    const count={}
    for (const [,mode,n,empty,regions] of xml.matchAll(/(Auto|Eco) Samples (\d+) • blank (\d+) • empty regions (\d+)/g)) {
        const title=mode==='Auto'?'Otomatis':'Hemat'
        count[mode]=Number(n)
        if(!previous) motion.push({title,n:Number(n),blank:Number(empty),regions:Number(regions)})
    }
    for (const [,key,s,w,h,n,median,p95,p99,memory] of xml.matchAll(series)) {
        const values=[median,p95,p99].map(v=>Number(v).toFixed(2).replace('.',','))
        const total=s||n||count[key.split(' ')[0]]
        assert(total && values.every(v=>v!=='NaN'),key)
        if(!previous) peak=Math.max(peak,Number(memory||0))
        const results=previous?oldTimes:times
        results.push({key,w:Number(w),h:Number(h),total,values,label:labels[key]})
    }
}
const pass=new Set()
let suites=0
for (const report of readdirSync(tests).filter(f=>/^TEST-.*\.xml$/.test(f))) {
    const src=readFileSync(join(tests,report),'utf8')
    const suite=src.match(/<testsuite\b[^>]*>/)?.[0]
    for (const stat of ['failures','errors','skipped']) assert(suite?.includes(stat+'="0"'),report+' '+stat)
    const cases=[...src.matchAll(/<testcase\b[^>]*>/g)]
    assert.equal(cases.length,Number(suite.match(/\btests="(\d+)"/)[1]))
    for (const [item] of cases) {
        const cls=item.match(/\bclassname="([^"]+)"/)[1].split('.').pop()
        const name=item.match(/\bname="([^"]+)"/)[1]
        pass.add(cls+'.'+name)
    }
    measurements(src)
    suites++
}
const sections={"M":"Peta 2D","G":"GPS dan arah","E":"Jelajah Bumi","T":"Tur GPX","D":"Medan 3D","P":"Kinerja dan ukuran","U":"Kontrol dan aksesibilitas"}
const expected=Object.keys(sections).flatMap((group,i)=>Array.from({length:[15,15,15,15,20,15,10][i]},
    (_,j)=>group+String(j+[16,1,23,21,21,13,1][i]).padStart(2,'0')))
const legacy=file('.local/43/baseline')
let retained=0
if(existsSync(legacy)) {
    for(const entry of readdirSync(legacy).filter(f=>/^TEST-.*\.xml$/.test(f))) {
        const raw=readFileSync(join(legacy,entry),'utf8')
        measurements(raw,true)
        for(const item of raw.match(/<testcase\b[^>]*>/g)||[]) {
            const cls=item.match(/\bclassname="([^"]+)"/)[1].split('.').pop()
            const name=item.match(/\bname="([^"]+)"/)[1]
            assert(pass.has(cls+'.'+name),cls+'.'+name+' is missing from the 4.2.0 suite')
            retained++
        }
    }
    assert.equal(retained,302)
}
// Use the current full test run. Never substitute results from an earlier
// candidate for the release that passed the full suite.
const previous=file('.local/43/timing42')
const pair=['EarthAssetTest','TrailScreenTest'].every(cls=>existsSync(join(previous,'TEST-id.haula.trail.'+cls+'.xml')))
if(pair) {
    oldTimes.length=0
    for (const name of ['EarthAssetTest','TrailScreenTest']) {
        const raw=readFileSync(join(previous,'TEST-id.haula.trail.'+name+'.xml'),'utf8')
        const header=raw.match(/<testsuite\b[^>]*>/)?.[0]
        for (const key of ['failures','errors','skipped']) assert(header?.includes(key+'="0"'))
        measurements(raw,true)
    }
    assert(oldTimes.length>=11)
}
assert.equal(motion.length,2)
assert(times.length>=11)
const motionResults=[...new Set(motion.map(x=>x.title))].map(title=>{
    const series=motion.filter(x=>x.title===title)
    const sum=k=>series.reduce((s,x)=>s+x[k],0)
    const n=sum('n')
    return '<p><b>'+title+'</b> · '+sum('blank')+' dari '+n+' gambar kosong. '+sum('regions')+' dari '+(n*12)+' bagian layar kosong.</p>'
}).join('')
const apk=readFileSync(file('out/Haula.apk'))
const hash=createHash('sha256').update(apk).digest('hex')
assert(hash===readFileSync(file('out/Haula.apk.sha256'),'utf8').split(/\s+/)[0])
assert(apk.length<100000000 && hash!=='0e48de0c2bc389dbe12030ccb993d5337e0b067af5a0b3919a486f4d65780f60')
const id=n=>n.toLocaleString('id-ID')
const delta=apk.length-99718671
const summary=`
<details open><summary>Ukuran rilis dan cakupan pemeriksaan</summary>
<div class="readout">
<div class="checks">
<p>APK 4.2.0<br><b>99.718.671 byte</b></p>
<p>APK 4.3.0<br><b>${id(apk.length)} byte</b> (${delta>=0?'+':''}${id(delta)})</p>
<p>Ruang ke batas 100 MB<br><b>${id(100000000-apk.length)} byte</b></p>
</div>
<p>${retained?retained+' uji dari versi 4.2.0 lulus kembali. ':''}Satu uji dapat mendukung beberapa butir. Pada beberapa fitur, komputer hanya menguji bagian yang dapat disimulasikan.</p>
<p>Akurasi GPS di hutan, kinerja GPU, suhu dan konsumsi baterai saat pendakian masih perlu diuji pada Motorola. Citra rinci tersedia di 53 area gunung.</p>
<p>Galeri pemeriksaan Andong memakai jalur contoh dan bacaan buatan. Tidak ada rekaman pribadi di laporan ini.</p>
<p><a href="../Haula.apk" download>APK Haula 4.3.0</a> · <a href="../../docs/tracking/haula-4.3.0.md">Catatan rilis</a> · <a href="../../PANDUAN.md">Panduan</a> · <a href="../Haula.apk.sha256">SHA-256</a></p>
</div></details>`
const rows=evidence.split(/\r?\n/).filter(s=>/^\| [A-Z]\d\d \|/.test(s)).map(s=>{
    const [,key,feature,src,name,state]=s.split('|').map(v=>v.replaceAll(String.fromCharCode(96),'').trim())
    for(const f of src.split(' ')) {
        assert(/^\w+\.kt$/.test(f) && existsSync(file('app/src/main/java/id/haula/trail',f)),key+' '+f)
    }
    assert(pass.has(name),key+' requires a passing test for '+name)
    assert(state.length>=28,key+' needs status')
    return {key,feature,src,name,state}
})
assert.deepEqual(rows.map(r=>r.key),expected)
for (const [,test] of evidence.matchAll(/`(\w+Test\.\w+)`/g)) assert(pass.has(test),test+' is missing')
const source=(folder,name)=>'app/src/'+folder+'/java/id/haula/trail/'+name
function sourceLink(name,test=false) {
    const kt=test?name.split('.')[0]+'.kt':name
    const path=(test?['test','fullMapTest','hostUi']:['main'])
        .map(folder=>source(folder,kt)).find(path=>existsSync(file(path)))
    assert(path,'Missing file for '+name)
    return '<a href="../../'+path+'" target="_blank" rel="noopener">'+esc(name)+'</a>'
}
const captions={
    'jejak-laju':'Dua cara membaca laju dari titik GPS',
    'jejak-waktu':'Waktu bergerak, aktif dan total perjalanan',
    'jejak-setapak':'Membandingkan rekaman contoh dan setapak terdekat',
    'jejak-tinjau':'Meninjau titik contoh dengan selisih terbesar',
    'tujuan-andong':'Ketinggian puncak dan elevasi model medan',
    'medan-arah':'Arah dan kemiringan lereng',
    'medan-titik':'Pembacaan titik pada permukaan',
    'medan-kamera':'Kamera Puncak dan sembilan pilihan lain',
    'kontrol-peta':'Atur tombol dan lihat contoh di layar',
    'peta-minimal':'Alat ringkas dengan akses lokasi',
    'peta-tangan-kiri':'Kontrol tangan kiri dan kontras luar ruang',
    'tur-kendali':'Kendali tur dan penanda pribadi',
    'tur-ulangi':'Memutar satu bagian A–B',
    'bumi-pilihan':'Urutan penerbangan Merbabu dan Rinjani',
    'medan-banding':'Perbandingan permukaan pada kamera yang sama',
    'medan-potongan':'Profil melintang di samping jalur',
    'gps-langit':'Satelit dan riwayat sinyal GPS simulasi',
    'gps-peringatan':'Peringatan GPS dan kerapatan elevasi saat peta digeser',
    'gps-tersaring':'Laporan saat semua bacaan GPS tersaring',
    'gps-grafik':'Akurasi saat rincian satelit belum tersedia',
    'medan-bebas':'Kendali arah, kemiringan dan pembesaran kamera',
    'peta-kembali':'Kembali ke peta setelah berpindah aplikasi',
    'bumi-favorit':'Daftar sudut pandang',
    'bumi-kamera':'Kemiringan dan jarak kamera virtual',
    'dasbor-urutan':'Menyusun angka utama',
    'gps-peta':'Pusatkan kamera di lokasi pengguna',
    'gps-bebas':'Arah kembali ke posisi saat peta digeser',
    'peta-putar':'Putar peta 2D',
    'peta-gerak':'Peta saat digerakkan cepat · Otomatis',
    'peta-gerak-hemat':'Peta saat digerakkan cepat · Hemat',
    'bumi-globe':'Jelajah Bumi',
    'bumi-merbabu':'Nama gunung di atas citra',
    'bumi-gps':'Posisi GPS di globe',
    'bumi-tur-mendatar':'Penggeser jarak dan tur di layar mendatar',
    'bumi-tur':'Tur di globe',
    'play-profil':'Tur dan grafik elevasi',
    'play-bebas':'Jelajahi sekitar tanpa jeda',
    'play-penuh':'Tur layar penuh',
    'tur-ikhtisar':'Seluruh GPX di medan',
    'tur-sinematik':'Kamera sinematik',
    'bumi-medan-penuh':'Medan bertekstur',
    'medan-land':'Medan dalam posisi mendatar',
    'grafis':'Peta dan grafis',
    'grafis-tur':'Pengaturan tur',
    'home':'Beranda',
    'checklist':'Daftar perlengkapan',
    'tab-malam':'Navigasi saat gelap'
}
const current=readdirSync(pages).filter(f=>/^[\w-]+\.png$/.test(f)).map(f=>f.slice(0,-4)).sort()
for(const name of Object.keys(captions)) assert(current.includes(name),'Missing preview '+name)
const names=[...new Set([...Object.keys(captions),...current])]
let pairs=0
const picture=(href,caption,title)=>`
<figure><figcaption>${caption}</figcaption>
<a href="${href}.png" target="_blank" rel="noopener"><img alt="${title}, ${caption}" loading="lazy" decoding="async" src="${href}.png"></a></figure>`
const cards=names.map(key=>{
    const pair=existsSync(file('out/pratinjau-4.2.0',key+'.png'))
    if(pair) pairs++
    const title=captions[key]??key.replaceAll('-',' ').replace(/^./,c=>c.toUpperCase())
    return `<article class="card" data-set="${pair?'pair':'new'}" data-key="${key}${key.startsWith('jejak-')?' andong':''}">
      <h3>${title}</h3><div class="photos">
      ${pair?picture('../pratinjau-4.2.0/'+key,'4.2.0',title):''}
      ${picture(key,pair?'4.3.0':'4.3.0 · Tangkapan baru',title)}
      </div></article>`
}).join('\n')
const items=rows.map(({key,feature,src,name,state})=>`
<article class="entry" data-set="${key[0]}">
  <strong>${key}</strong><div><h3>${esc(feature)}</h3>
  <p>${esc(state)}</p><small>${src.split(' ').map(f=>sourceLink(f)).join(' · ')}</small>
  <code>${sourceLink(name,true)}</code></div><span>Uji terkait lulus</span>
</article>`).join('\n')
const group=k=>k.includes('Map')?0:k==='Terrain rotation'?1:2
const entries=times.sort((a,b)=>group(a.key)-group(b.key)||a.h-b.h||a.key.localeCompare(b.key))
    .map(({key,w,h,total,values,label})=>{
        const ref=oldTimes.find(x=>x.key===key && x.w===w && x.h===h && x.total==total)
        const baseline=ref?.values[0]??'—'
        const change=ref?Number(values[0].replace(',','.'))-Number(baseline.replace(',','.')):null
        const diff=change===null?'—':(change>0?'+':'')+change.toFixed(2).replace('.',',')
        return `<tr><th scope="row">${label}</th><td>${w} × ${h}</td><td>${total}</td><td>${baseline}</td><td><b>${values[0]}</b></td><td>${diff}</td><td>${values[1]}</td><td>${values[2]}</td></tr>`
    }).join('')
const performance=entries?`
<details><summary>Waktu gambar dan pemeriksaan layar kosong</summary>
<div class="readout">
<p>Angka berikut berasal dari komputer. Peta 2D mengukur perubahan kamera dan panggilan gambar. Medan 3D mengukur pembuatan gambar baru di CPU. Waktu ini belum mengukur layar atau baterai Motorola.</p>
<div class="checks">${motionResults}</div>
<div class="scroll" tabindex="0" role="region" aria-label="Geser untuk melihat waktu penggambaran">
<table><caption>Waktu penggambaran dalam milidetik</caption>
<thead><tr><th scope="col">Skenario</th><th scope="col">Piksel</th><th scope="col">Sampel</th>
<th scope="col">Median 4.2</th><th scope="col">Median 4.3</th><th scope="col">Selisih</th><th scope="col">P95 4.3</th><th scope="col">P99 4.3</th></tr></thead>
<tbody>${entries}</tbody></table>
</div>
<p>Semakin kecil waktunya, semakin cepat proses tersebut. Angka positif berarti 4.3 memerlukan waktu lebih lama. P95 dan P99 menunjukkan waktu yang cukup untuk menyelesaikan 95% dan 99% sampel per putaran.</p>
<p>${pair?'Pengukuran 4.2 memakai uji gerak tersendiri. Pengukuran 4.3 diambil dari rangkaian uji akhir di komputer yang sama.':'Angka 4.2 diambil dari arsip uji dengan skenario, ukuran dan jumlah sampel yang sama.'} Pada 4.3, detail dan pemrosesan gambar berubah. Beban komputer juga bisa berbeda antarsesi. Tanda — berarti nilai pembanding tidak tersedia.</p>
${peak?'<p>Angka tertinggi yang terbaca selama sampel tur adalah '+peak+' MiB pada memori Java proses pengujian di komputer. Penggunaan RAM aplikasi di HP masih perlu diukur.</p>':''}
</div></details>`:''
const html=`<!doctype html>
<html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Haula 4.3.0 · Hasil uji komputer</title>
<style>
*{box-sizing:border-box}body{margin:0;color:#16372e;background:#f5f6f1;font:16px/1.55 system-ui,sans-serif}
main,header>div,nav>div{width:min(95%,1180px);margin:auto}
header{background:#0c4036;color:#f9fbef}header>div{padding:44px 8px 36px}header b{color:#d4ef94;letter-spacing:.14em;font-size:13px}
h1{font-size:clamp(28px,4vw,48px);letter-spacing:-.04em;margin:.25em 0}header p{max-width:680px;margin:0 0 20px;color:#e0eee8}
ul{display:flex;list-style:none;flex-wrap:wrap;gap:14px 36px;padding:0;margin:0}li strong{font-size:24px;color:#daf3a0;margin-right:4px}
details{margin:18px 0 12px;border:1px solid #d5e0d9;border-radius:15px;background:white}
summary{cursor:pointer;padding:13px 18px;font-weight:650;color:#154e3f}summary::marker{color:#467655}
.readout{padding:0 18px 10px}.readout p{font-size:14px;margin:5px 0 12px;max-width:880px}
.checks{display:flex;gap:12px;flex-wrap:wrap;margin:12px 0}.checks p{background:#edf5ef;padding:12px 15px;border-radius:10px;margin:0;flex:1 1 300px}
.scroll{overflow:auto}table{font-size:14px;width:100%;border-collapse:collapse;white-space:nowrap;text-align:right;margin-bottom:12px;font-variant-numeric:tabular-nums}
caption{font-weight:700;text-align:left;padding:10px 0}th,td{padding:7px 10px;border-bottom:1px solid #e1e9e6}tr>:first-child{text-align:left}
tbody th{font-weight:500}thead{background:#134d40;color:#fff}tbody tr:nth-child(even){background:#f5f8f5}
.entry a{color:inherit;text-underline-offset:3px}.entry a:hover{color:#177259}
nav{position:sticky;top:0;background:#f5f6f1f7;border-bottom:1px solid #d6ded8;z-index:2}
nav>div{display:flex;align-items:center;gap:12px;flex-wrap:wrap;padding:12px 0}
nav button,select,input{font:inherit;min-height:44px;border-radius:12px;padding:9px 14px;border:1px solid #c8d6ce;background:white;color:inherit}
button,select{cursor:pointer}button[aria-pressed=true]{background:#124d40;color:white;border-color:#124d40}
input{flex:1;min-width:200px}select{max-width:100%}h3{font-size:16px;margin:0}
#gallery{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(460px,100%),1fr));gap:18px;padding-bottom:32px}
.card,.entry{background:white;box-shadow:0 2px 8px #0b402805;border:1px solid #dde4de;border-radius:20px;padding:18px}
.photos{display:flex;gap:12px;justify-content:center;align-items:flex-start}figure{flex:1;min-width:0;margin:0;text-align:center}
figcaption{color:#54665e;font-weight:650;font-size:13px;margin:12px 0 7px}figure:last-child figcaption{color:#096052}
img{max-width:100%;max-height:535px;border-radius:10px;border:1px solid #e1e8e3}a:focus-visible img,a:hover img{outline:2px solid #217660}
.entry{display:grid;grid-template-columns:48px minmax(0,1fr) auto;gap:10px;margin:0 0 10px}
.entry strong{color:#206151}.entry p{color:#48665b;margin:5px 0}.entry code,.entry small{display:block;overflow-wrap:anywhere}
.entry code{font-size:13px;color:#385a70}.entry span{padding:4px 10px;background:#eaf5db;border-radius:30px;height:fit-content;font-weight:700;font-size:13px}
#count{font-size:14px;color:#476256;margin:18px 4px}section[hidden],article[hidden],#gallery[hidden]{display:none}
@media(max-width:660px){nav>div{gap:6px}nav button,select,input{flex:1;flex-basis:40%;min-width:0;font-size:13px;padding:7px}
header>div{padding:24px 6px}ul{gap:8px 15px}li{font-size:13px}li strong{font-size:18px}.card,.entry{padding:12px}.entry{grid-template-columns:36px minmax(0,1fr)}.entry span{grid-column:2;justify-self:start}}
</style>
<header><div><b>HAULA &nbsp; / &nbsp; 4.3.0</b><h1>Jelajahi hasil uji</h1>
<p>Tangkapan layar berasal dari simulasi Android di komputer. Beberapa adegan memakai titik atau waktu yang berbeda. Hasil di Motorola belum diukur.</p>
<ul><li><strong>${pass.size}</strong> uji lulus</li><li><strong>${rows.length}</strong> butir pengembangan</li>
<li><strong>${pairs}</strong> pasangan tampilan</li><li><strong>${names.length}</strong> gambar 4.3.0</li></ul></div></header>
<nav><div>
<button id="showGallery" aria-pressed="true">Perbandingan</button>
<button id="showChecks" aria-pressed="false">Daftar 105 butir</button>
<input type="search" id="query" placeholder="Cari GPS, medan, tur…" aria-label="Cari pada hasil">
<select id="filter" aria-label="Pilih kelompok"></select>
</div></nav>
<main>${summary}${performance}<p id="count" aria-live="polite"></p>
<section id="gallery" aria-label="Perbandingan antarmuka">${cards}</section>
<section id="list" hidden aria-label="Status 105 penyempurnaan">${items}</section>
</main>
<script>
const el=id=>document.getElementById(id)
let checks=false
function apply(){
    const term=el('query').value.trim().toLowerCase(), set=el('filter').value
    let count=0
    for(const card of el(checks?'list':'gallery').children){
        card.hidden=!!((set && card.dataset.set!==set) || !(card.textContent+' '+(card.dataset.key||'')).toLowerCase().includes(term))
        if(!card.hidden)count++
    }
    el('count').textContent=count?count+(checks?' butir · Nama uji menunjukkan bukti terkait di komputer.':' tampilan · Ketuk gambar untuk membukanya dalam ukuran asli.'):'Tidak ada hasil. Coba kata atau kelompok lain.'
}
function view(b){
    checks=b
    el('list').hidden=!b
    el('gallery').hidden=b
    el('showGallery').setAttribute('aria-pressed',String(!b))
    el('showChecks').setAttribute('aria-pressed',String(b))
    const groups=b?${JSON.stringify(sections)}:{pair:'Berpasangan',new:'Tangkapan baru'}
    el('filter').replaceChildren(new Option('Semua kelompok',''),...Object.entries(groups).map(([k,v])=>new Option(v,k)))
    apply()
}
el('showGallery').onclick=()=>view(false)
el('showChecks').onclick=()=>view(true)
el('query').oninput=el('filter').onchange=apply
const initial=location.hash.slice(1).toUpperCase()
const showItem=/^[MGETDPU][0-9]{2}$/.test(initial)
if (showItem) el('query').value=initial
if (initial==='ANDONG') el('query').value='Andong'
view(showItem)
</script></html>`
writeFileSync(join(pages,'index.html'),html)
console.log({suites,tests:pass.size,requirements:rows.length,captures:names.length,pairs,retained,delta,bytes:apk.length,hash})
