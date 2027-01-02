// Overview geometry is encoded as raw Float bits. Delta coding operates on
// the integer bit pattern, never on the value. No coordinate rounding.
import {strict as assert} from 'node:assert'
import {readFileSync,writeFileSync} from 'node:fs'
import {deflateRawSync} from 'node:zlib'
import {join} from 'node:path'

function transform(data,decode) {
    const shapes=data.readUInt32BE(decode?4:0)
    const header=4+shapes*5
    const count=decode?data.readUInt32BE(8):(data.length-header)/8
    assert(Number.isInteger(count) && count>0 && count<1000000 && shapes>0 && shapes<10000)
    // Signs and the following pairs of bits form planes. Each plane is
    // byte aligned. One final most significant bit closes each axis.
    const one=Math.ceil(count/8), pair=Math.ceil(count/4), axis=2*one+15*pair
    const out=Buffer.alloc(decode?header+count*8:header+8+2*axis)
    const raw=decode?out:data, packed=decode?data:out
    assert.equal(packed.length,header+8+2*axis)
    if (decode) assert.equal(packed.readUInt32BE(),0x484f5631)
    else {
        packed.writeUInt32BE(0x484f5631)
        packed.writeUInt32BE(shapes,4)
        packed.writeUInt32BE(count,8)
    }
    if (decode) raw.writeUInt32BE(shapes)
    let r=4,h=12,index=0
    const prior=[0,0]
    for(let s=0;s<shapes;s++){
        if(decode) packed.copy(raw,r,h,h+5)
        else raw.copy(packed,h,r,r+5)
        const vertices=raw.readUInt32BE(r+1)
        h+=5;r+=5
        assert(vertices>0 && vertices<=count-index)
        for(let v=0;v<vertices;v++,index++){
            for(let j=0;j<2;j++){
                let q=header+8+j*axis
                let bits=0
                if(!decode){
                    const point=raw.readInt32BE(r),d=(point-prior[j])|0
                    prior[j]=point
                    bits=(d<<1)^(d>>31)
                }
                for(let p=0;p<32;){
                    const single=p===0 || p===31
                    const size=single?1:2, mask=single?1:3
                    const pos=q+((index*size)>>3), shift=(index*size)&7
                    if (decode) bits|=((packed[pos]>>>shift)&mask)<<p
                    else packed[pos]|=((bits>>>p)&mask)<<shift
                    p+=size;q+=single?one:pair
                }
                if(decode) {
                    prior[j]=(prior[j]+((bits>>>1)^-(bits&1)))|0
                    raw.writeInt32BE(prior[j],r)
                }
                r+=4
            }
        }
    }
    assert.equal(index,count)
    assert.equal(r,raw.length)
    return out
}

export function overview(src,out,check) {
    const name='overview.dat', input=readFileSync(join(src,name)), dest=join(out,name)
    const packed=transform(input,false)
    assert(input.equals(transform(packed,true)))
    if (check) assert(packed.equals(readFileSync(dest)))
    else writeFileSync(dest,packed)
    console.log(name,packed.readUInt32BE(4),'polygons,',packed.readUInt32BE(8),'points, lossless',input.length,'bytes, raw DEFLATE estimate',deflateRawSync(packed,{level:9}).length)
}
