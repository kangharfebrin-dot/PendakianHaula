// Prepare public, georeferenced inputs for Haula's offline satellite layer.
// Uses only Node built-ins. Never reads user files or Android data. Network
// access is allowed only with the explicit --acquire option during development.
import {readFileSync, existsSync, writeFileSync, mkdirSync} from 'node:fs'
import {inflateSync} from 'node:zlib'
import {createHash} from 'node:crypto'
import {setTimeout as sleep} from 'node:timers/promises'
import assert from 'node:assert/strict'

const dir='mapdata/orbit'
const allow=process.argv.includes('--acquire')
const verify=process.argv.includes('--verify')
check(!verify || !allow,'--verify only reads the local cache')
const nasa='https://assets.science.nasa.gov/content/dam/science/esd/eo/images/bmng/'
const base='https://sentinel-cogs.s3.us-west-2.amazonaws.com/sentinel-s2-l2a-cogs/'
const search='https://earth-search.aws.element84.com/v1/search'
const digest=v=>createHash('sha256').update(v).digest('hex')
const save=(p,d)=>writeFileSync(dir+'/'+p,d)
const get=p=>readFileSync(dir+'/'+p)
const has=p=>existsSync(dir+'/'+p)
if(!verify) mkdirSync(dir+'/blocks',{recursive:true})
const deg=Math.PI/180
const list=readFileSync('scripts/detail.tsv','utf8').trim().split(/\r?\n/).slice(0,53).map((s,i)=>{
  const [lat,lon,name]=s.split('\t')
  assert.ok(+lat > -12 && +lat < 7 && +lon > 94 && +lon < 142)
  return {id:i+1,lat:+lat,lon:+lon,name}
})
const locked=existsSync('scripts/earth-scenes.json') ? JSON.parse(readFileSync('scripts/earth-scenes.json')) : null
function check(r,why) { if(!r) throw Error(why) }

async function request(url,lo=0,length=0){
  const marble=url.startsWith(nasa)
  check(allow && (url.startsWith(search+'?') || url.startsWith(base) || marble),'Offline input unavailable '+url)
  for(let trial=0;;trial++){
    try{
      const headers=length?{Range:'bytes='+lo+'-'+(lo+length-1)}:{}
      const resp=await fetch(url,{headers,redirect:'error',signal:AbortSignal.timeout(marble?180000:45000)})
      if(length && (resp.status!==206 || !resp.headers.get('content-range')?.startsWith('bytes '+lo+'-'+(lo+length-1)+'/'))){
        await resp.body?.cancel()
        throw Error('Unexpected byte range '+resp.status+' '+url)
      }
      if(!resp.ok) throw Error('HTTP '+resp.status+' '+url)
      const limit=(marble?70:12)*1024*1024
      check(+resp.headers.get('content-length')<limit,'Unexpected response size')
      const data=Buffer.from(await resp.arrayBuffer())
      check(data.length<limit,'Unexpected asset size')
      if(length) assert.equal(data.length,length)
      return data
    }catch(e){
      if(trial===2) throw e
      await sleep(450 * (1+trial))
    }
  }
}

// NASA Blue Marble, August 2004. The URLs and checksums are pinned in this project.
async function prepareMarbles() {
  const manifest=readFileSync('scripts/earth-sources.sha256','utf8').trim().split(/\r?\n/)
  assert.equal(manifest.length,4)
  for(const line of manifest) {
    const [sha,name]=line.split('  ')
    check(/^[0-9a-f]{64}$/.test(sha) && /^world\.[\w.]+\.jpg$/.test(name),'Invalid NASA input')
    const type=name.startsWith('world.topo.')?'bmng-topography-bathymetry':'bmng-base'
    const data=has(name)?get(name):await request(nasa+type+'/august/'+name)
    assert.equal(digest(data),sha,'Unexpected NASA data for '+name)
    if(!has(name))save(name,data)
  }
}

async function range(url,lo,size) {
  check(Number.isSafeInteger(lo) && lo>=0 && size>0 && size<=5*1024*1024,'Bad COG byte range')
  const p='blocks/'+digest(url).slice(0,25)+'-'+lo+'-'+size
  if(has(p)){const data=get(p);if(data.length===size) return data}
  const b=await request(url,lo,size)
  save(p,b)
  return b
}

// WGS 84 transverse Mercator. Scene EPSG, rather than the summit's own
// hemisphere and zone, defines the false northing and central meridian.
function xy(lat,lon,epsg){
  const zone=epsg%100
  check(zone>=46 && zone<=55 && [326,327].includes(Math.floor(epsg/100)),'Unrecognised scene CRS')
  const phi=lat*deg,l=(lon-(zone*6-183))*deg
  const a=6378137,k=.9996,e=.0066943799901413165,e2=e*e,e3=e*e2
  const s=Math.sin(phi),c=Math.cos(phi),t=Math.tan(phi),T=t*t,C=e/(1-e)*c*c,A=c*l
  const N=a/Math.sqrt(1-e*s*s),M=a*((1-e/4-3*e2/64-5*e3/256)*phi-(3*e/8+3*e2/32+45*e3/1024)*Math.sin(2*phi)
      +(15*e2/256+45*e3/1024)*Math.sin(4*phi)-35*e3/3072*Math.sin(6*phi))
  return [500000+k*N*(A+(1-T+C)*A**3/6+(5-18*T+T*T+72*C-58*e/(1-e))*A**5/120),
    (epsg>=32700?1e7:0)+k*(M+N*t*(A*A/2+(5-T+9*C+4*C*C)*A**4/24+(61-58*T+T*T+600*C-330*e/(1-e))*A**6/720))]
}
assert.deepEqual(xy(0,111,32749),[500000,10000000])
const sizeM=11520
const bounds=p=>{
  const h=sizeM/(6371000*deg)*.5,w=h/Math.cos(p.lat*deg)
  return [p.lon-w,p.lat-h,p.lon+w,p.lat+h]
}

async function options(p,year) {
  const f='tiles-'+p.id+'-'+year+'.json'
  if(has(f))return JSON.parse(get(f))
  const url=search+'?collections=sentinel-2-l2a&limit=100&bbox='+bounds(p).map(v=>v.toFixed(5)).join(',')+
    '&datetime='+year+'-05-01T00:00:00Z/'+year+'-10-31T23:59:59Z'
  const reply=JSON.parse(await request(url))
  const records=[]
  for(const s of reply.features) {
    const v=s.assets.visual, crs=s.properties['proj:epsg']
    if(!v || !s.assets.scl || !crs || !v.href.startsWith(base) || !s.assets.scl.href.startsWith(base) || !v['proj:transform'])continue
    const [step,,west,,,north]=v['proj:transform']
    if(step!==10 || !v.href.endsWith('/TCI.tif')||s.assets.scl.href!==v.href.replace('TCI.tif','SCL.tif')) continue
    const [x,y]=xy(p.lat,p.lon,crs)
    const margin=Math.min(x-west,west+109800-x,north-y,y-north+109800)
    if (margin < -1200)continue
    records.push({id:s.id,root:v.href.slice(base.length,-7),crs,west,north,margin:Math.floor(margin),
      score:Math.round(100*s.properties['eo:cloud_cover']+35*(s.properties['s2:nodata_pixel_percentage']||0)
              +Math.max(0,6100-margin)*1.25)/100})
  }
  records.sort((a,b)=>a.score-b.score)
  save(f,JSON.stringify(records))
  return records
}

function ifd(header,start){
  check(header.readUInt32LE(0)===0x002a4949,'Little-endian ClassicTIFF required')
  const n=header.readUInt16LE(start)
  const tags={}
  for(let offset=start+2;offset<start+2+n*12;offset+=12){
    const tag=header.readUInt16LE(offset),type=header.readUInt16LE(offset+2)
    if(tag>=330|| ![3,4].includes(type))continue
    const size=type===3?2:4, count=header.readUInt32LE(offset+4)
    const pos=count*size>4?header.readUInt32LE(offset+8):offset+8
    check(count<=4096,'Invalid table')
    tags[tag]=Array.from({length:count},(_,i)=>header.readUIntLE(pos+i*size,size))
  }
  tags.next=header.readUInt32LE(start+2+n*12)
  return tags
}

// Fetch only the COG blocks within the published summit square. Every offset,
// length, compressed block and output dimension is checked before use.
async function blocks(p,scene,visual){
  check(/^[0-9]{2}\/[A-Z]\/[A-Z]{2}\/\d{4}\/\d{1,2}\/S2[ABC]_[0-9A-Z_]+\/$/.test(scene.root),'Invalid public scene path '+scene.root)
  const url=base+scene.root+(visual?'TCI.tif':'SCL.tif')
  const head=await range(url,0,16384)
  let off=head.readUInt32LE(4),tags
  while(off){
    tags=ifd(head,off)
    if(tags[256][0]===5490 && tags[277][0]===(visual?3:1))break
    off=tags.next
  }
  check(off && tags[257][0]===5490 && tags[259][0]===8 && tags[258][0]===8 && tags[284][0]===1,'Expected 20m COG')
  const side=tags[322][0],cols=Math.ceil(5490/side),channels=tags[277][0]
  check(side===tags[323][0] && side>=128 && side<=1024,'Unexpected tile width')
  const [w,s,e,n]=bounds(p)
  const grid=(lat,lon)=>{const [x,y]=xy(lat,lon,scene.crs);return [(x-scene.west)/20-.5,(scene.north-y)/20-.5]}
  const corners=[grid(n,w),grid(n,e),grid(s,w),grid(s,e)]
  const bound=(idx,max)=>Math.floor(((max?Math.max:Math.min)(...corners.map(v=>v[idx]))+(max?3:-3))/side)
  const tiles=new Map()
  const todo=[]
  for(let ty=Math.max(0,bound(1,0));ty<=Math.min(cols-1,bound(1,1));ty++)
  for(let tx=Math.max(0,bound(0,0));tx<=Math.min(cols-1,bound(0,1));tx++)todo.push(ty*cols+tx)
  // For small classification blocks, one coalesced read per row.
  for(let j=0;j<todo.length;){
    const left=todo[j],from=tags[324][left]
    let right=j
    while(right+1<todo.length && todo[right+1]===todo[right]+1 &&
          tags[324][todo[right+1]]+tags[325][todo[right+1]]-from <= 4600000) right++
    const last=todo[right]
    const data=await range(url,from,tags[324][last]+tags[325][last]-from)
    for(;j<=right;j++) {
      const i=todo[j],at=tags[324][i]-from,len=tags[325][i]
      const block=inflateSync(data.subarray(at,at+len),{maxOutputLength:side*side*channels})
      assert.equal(block.length,side*side*channels)
      if(tags[317]?.[0]===2){
        for(let r=0;r<side;r++){
          const end=(r+1)*side*channels
          for(let z=r*side*channels+channels;z<end;z++) block[z]+=block[z-channels]
        }
      }else check((tags[317]?.[0]||1)===1,'Unsupported TIFF predictor')
      tiles.set(i,block)
    }
  }
  const tile=(x,y)=>tiles.get(Math.floor(y/side)*cols+Math.floor(x/side))
  const value=(x,y,c)=>{
    if(x<0||x>=5490||y<0||y>=5490)return 0
    return tile(x,y)[((y%side)*side+x%side)*channels+c]
  }
  const npx=576,output=Buffer.alloc(npx*npx*channels)
  for(let y=0;y<npx;y++){
    const lat=n-(y+.5)/npx*(n-s)
    const a=grid(lat,w),b=grid(lat,e)
    for(let x=0;x<npx;x++){
      const q=(x+.5)/npx,u=a[0]+(b[0]-a[0])*q,v=a[1]+(b[1]-a[1])*q
      const ptr=(y*npx+x)*channels
      if(visual) {
        const ix=Math.floor(u),iy=Math.floor(v),dx=u-ix,dy=v-iy
        for(let c=0;c<3;c++)output[ptr+c]=Math.round(
          (value(ix,iy,c)*(1-dx)+value(ix+1,iy,c)*dx)*(1-dy)+
          (value(ix,iy+1,c)*(1-dx)+value(ix+1,iy+1,c)*dx)*dy)
      }else output[ptr]=value(Math.round(u),Math.round(v),0)
    }
  }
  return output
}
function acceptable(k){return k===2 || k===4 || k===5 || k===6 || k===7 || k===11}
const total=576*576
function uncovered(mask){let bad=0;for(let i=0;i<total;i++)if(!acceptable(mask[i]))bad++;return bad/total}
async function collect(p) {
  const meta=p.id+'.json'
  const raw=p.id+'.rgb'
  const lock=locked?.find(a=>a.id===p.id)
  if(locked)check(lock,'Missing Earth manifest entry '+p.id)
  if(!verify && has(meta) && has(raw) && digest(get(raw))===(lock||JSON.parse(get(meta))).sha &&
      (lock ? JSON.stringify(lock)===get(meta).toString() : !JSON.parse(get(meta)).blank))return
  const scores=[]
  const seenIds=new Set()
  if(lock){
    for(const rec of lock.scenes)scores.push({rec,mask:await blocks(p,rec,false)})
  }else{
    for(const year of [2024,2023,2025]){
      const candidates=await options(p,year)
      for(const rec of candidates.slice(0,year===2024?8:6)){
        if(seenIds.has(rec.id)) continue
        seenIds.add(rec.id)
        try{
          const mask=await blocks(p,rec,false)
          const gap=uncovered(mask)
          scores.push({rec,mask,gap})
          if(gap<.004)break
        }catch(error){console.log('skip',rec.id,String(error).slice(0,112))}
      }
      scores.sort((a,b)=>a.gap-b.gap)
      if(scores.length && scores[0].gap<.025)break
    }
    check(scores.length>0,'No source for '+p.name)
    const used=[scores.shift()],combined=Buffer.from(used[0].mask)
    while(uncovered(combined)>.008 && used.length<4){
      let winner=null,best=0
      for(const a of scores) {
        let count=0
        for(let i=0;i<total;i++)if(!acceptable(combined[i]) && acceptable(a.mask[i]))count++
        if(count>best){winner=a;best=count}
      }
      if(!winner || best<300)break
      for(let i=0;i<total;i++)if(!acceptable(combined[i]))combined[i]=winner.mask[i]
      used.push(winner)
    }
    scores.splice(0,scores.length,...used)
  }
  const picture=Buffer.alloc(total*3),mask=Buffer.alloc(total)
  for(let ri=0;ri<scores.length;ri++){
    const entry=scores[ri]
    const colors=await blocks(p,entry.rec,true)
    for(let i=0;i<total;i++) {
      if(ri>0 && (acceptable(mask[i]) || !acceptable(entry.mask[i])))continue
      if(!(colors[3*i]||colors[3*i+1]||colors[3*i+2]))continue
      for(let c=0;c<3;c++)picture[3*i+c]=colors[3*i+c]
      mask[i]=entry.mask[i]
    }
  }
  // A granule border can cross a summit square. Fill actual missing samples
  // from another public granule, without painting an invented colour over them.
  if(!lock && mask.includes(0)) {
    for(const year of [2024,2023,2025]) {
      const optionsLeft=(await options(p,year)).filter(rec=>!scores.some(e=>e.rec.id===rec.id))
      const chosen=new Map()
      for(const rec of optionsLeft)if(!chosen.has(rec.root.slice(0,7)))chosen.set(rec.root.slice(0,7),rec)
      for(const rec of [...chosen.values(),...optionsLeft.slice(1,4)]){
        if(!mask.includes(0))break
        if(scores.some(e=>e.rec.id===rec.id))continue
        const second=await blocks(p,rec,false)
        let improves=false
        for(let i=0;i<total;i++)if(mask[i]===0 && acceptable(second[i])){improves=true;break}
        if(!improves)continue
        const colors=await blocks(p,rec,true)
        scores.push({rec,mask:second})
        for(let i=0;i<total;i++) if(!acceptable(mask[i])&&acceptable(second[i])&&
           (colors[3*i]||colors[3*i+1]||colors[3*i+2])){
          for(let c=0;c<3;c++)picture[3*i+c]=colors[3*i+c]
          mask[i]=second[i]
        }
      }
      if(!mask.includes(0))break
    }
  }
  const gap=+(uncovered(mask)*100).toFixed(2)
  let blank=0
  for(let i=0;i<total;i++)if(!mask[i])blank++
  const info={...p,sizeM,sha:digest(picture),gap,blank,scenes:scores.map(v=>v.rec)}
  if(lock)assert.deepEqual(info,lock)
  if(verify) {
    assert.equal(info.sha,digest(get(raw)),'Cached RGB differs for '+p.id)
    assert.deepEqual(info,JSON.parse(get(meta)))
    return
  }
  console.log('Area',p.id,p.name,'flagged',gap+'%','no-data',blank,scores.map(e=>e.rec.id).join(' '))
  save(raw,picture);save(meta,JSON.stringify(info))
}
if(verify)check(locked?.length===53 && list.length===53,'Missing scene manifest')
await prepareMarbles()
const queue=verify?[...list]:list.filter(p=>p.id>=+(process.env.FIRST||1) && p.id<=+(process.env.LAST||53))
let failures=0
async function worker(){
  for(let p;p=queue.shift();){
    try{await collect(p)}catch(e){console.error('AREA ERROR',p.id,e);failures++}
  }
}
await Promise.all([worker(),worker(),worker()])
if(failures)process.exitCode=1
if(!failures){
  const done=list.filter(p=>has(p.id+'.json')).map(p=>JSON.parse(get(p.id+'.json')))
  console.log(done.length,verify?'public mountain areas rebuilt and verified offline':'public mountain areas prepared')
  if(done.length===53 && !locked && process.argv.includes('--freeze')){
    writeFileSync('scripts/earth-scenes.json',JSON.stringify(done,null,1)+'\n')
  }
}
