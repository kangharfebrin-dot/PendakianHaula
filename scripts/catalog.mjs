// Offline build tool. Columns keep their input order, including empty notes.
// Coordinates have exactly six decimal places. Split zig-zag deltas into
// two low bytes and one variable-length high stream before APK DEFLATE.
import {readFileSync,writeFileSync,mkdirSync,realpathSync} from "node:fs"
import {join} from "node:path"
import {strict as assert} from "node:assert"
import {deflateRawSync} from "node:zlib"

import {overview} from './overview.mjs'

const [src,out,check]=process.argv.slice(2)
assert(src && out)
if (!check) mkdirSync(out,{recursive:true})
assert.notEqual(realpathSync(src),realpathSync(out),'Keep the generated catalogue separate from the sources')
overview(src,out,check)
for (const [name,c,start] of [['peaks.tsv',7,2],['spots.tsv',4,1]]) {
    const b=readFileSync(join(src,name))
    const source=b.toString('utf8')
    const nl=source.endsWith('\r\n')?'\r\n':'\n'
    assert(source.endsWith(nl),'Catalogue must end with a newline')
    const rows=source.slice(0,-nl.length).split(nl).map(l=>{
        assert(!/[\r\n]/.test(l),'Mixed catalogue line endings')
        return l.split('\t')
    })
    const n=rows.length
    assert(n>=1 && n<=100000 && rows.every(v=>v.length===c))
    const packed=[72,67,84,49,c,start,nl.length]
    function int(x) {
        while(x>=128){packed.push((x&127)|128);x>>>=7}
        packed.push(x)
    }
    int(n)
    for(let col=0;col<c;col++){
        if(col!==start && col!==start+1){
            const text=Buffer.from(rows.map(r=>r[col]).join('\n')+'\n')
            int(text.length)
            for(let v of text)packed.push(v)
            continue
        }
        let last=0
        const values=rows.map(r=>{
            assert(/^-?\d+\.\d{6}$/.test(r[col]))
            const pos=Math.round(Number(r[col])*1e6), delta=pos-last
            assert(Math.abs(pos)<=180000000)
            last=pos
            return (delta<<1)^(delta>>31)
        })
        for(let a=0;a<16;a+=8) for(let v of values)packed.push((v>>>a)&255)
        for(let v of values)int(v>>>16)
    }
    const dest=join(out,name)
    const buf=Buffer.from(packed)
    if (check) assert(buf.equals(readFileSync(dest)))
    let ptr=7
    const read=()=>{
        let y=0,a=0,bt
        do {bt=buf[ptr++];y|=(bt&127)<<a;a+=7}while(bt>=128)
        return y
    }
    const count=read(), cols=[]
    for(let col=0;col<c;col++){
        if(col!==start && col!==start+1){
            const length=read()
            cols.push(buf.toString('utf8',ptr,ptr+length-1).split('\n'))
            ptr+=length
        }else{
            const values=Array(count).fill(0)
            let last=0
            for(let a=0;a<16;a+=8)for(let j=0;j<count;j++)values[j]|=buf[ptr++]<<a
            for(let j=0;j<count;j++)values[j]|=read()<<16
            cols.push(values.map(v=>{last+=(v>>>1)^-(v&1);return (last/1e6).toFixed(6)}))
        }
    }
    assert.equal(ptr,buf.length)
    const back=Buffer.from(cols[0].map((_,i)=>cols.map(x=>x[i]).join('\t')+nl).join(''))
    assert(back.equals(b))
    if (!check) writeFileSync(dest,buf)
    console.log(name,count,"rows, lossless",back.length,"bytes, raw DEFLATE estimate",deflateRawSync(buf,{level:9}).length)
}
