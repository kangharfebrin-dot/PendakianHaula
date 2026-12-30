package id.haula.trail

import kotlin.math.*

/** Fixed QR version 6-L. UTF-8 ECI, one byte segment, two blocks of 68+18
 * codewords. No external encoder or URI scheme. Callers opt in per field. */
internal object EmergencyCode {
    const val maxBytes=133
    const val side=41
    private val format=intArrayOf(0x77c4,0x72f3,0x7daa,0x789d,0x662f,0x6318,0x6c41,0x6976)

    private fun times(a:Int,b:Int):Int {
        var x=a
        var y=b
        var sum=0
        while(y>0) {
            if(y and 1 !=0) sum=sum xor x
            y=y ushr 1
            x=x shl 1
            if (x>=256) x=x xor 0x11d
        }
        return sum
    }

    private fun block(data:IntArray,start:Int):IntArray {
        val g=IntArray(19)
        g[0]=1
        var root=1
        for (i in 1..18) {
            for (j in i downTo 1) g[j]=g[j] xor times(g[j-1],root)
            root=times(root,2)
        }
        val work=IntArray(86)
        data.copyInto(work,0,start,start+68)
        for (i in 0 until 68) {
            val lead=work[i]
            for (j in 0..18) work[i+j]=work[i+j] xor times(lead,g[j])
        }
        data.copyInto(work,0,start,start+68)
        return work
    }

    internal fun words(text:String): IntArray {
        val message=text.toByteArray(Charsets.UTF_8)
        require(message.size in 1..maxBytes)
        val data=IntArray(136)
        data[0]=0x71 // 0111 ECI, 00011010 UTF-8, 0100 byte segment
        data[1]=0xa4
        data[2]=message.size
        for(i in message.indices) data[3+i]=message[i].toInt() and 255
        // Up to four terminator bits and zeros to the next byte, then pads.
        for (i in message.size+4..135) data[i]=if ((i-message.size)%2==0) 236 else 17
        val a=block(data,0)
        val b=block(data,68)
        return IntArray(172){ if (it%2==0) a[it/2] else b[it/2] }
    }

    private fun invert(mask:Int,row:Int,col:Int):Boolean=when(mask) {
        0 -> (row+col)%2==0
        1 -> row%2==0
        2 -> col%3==0
        3 -> (row+col)%3==0
        4 -> (row/2+col/3)%2==0
        5 -> (row*col)%2+(row*col)%3==0
        6 -> ((row*col)%2+(row*col)%3)%2==0
        else -> ((row+col)%2+(row*col)%3)%2==0
    }

    private fun score(c:BooleanArray):Int {
        var penalty=abs(100*c.count { it }/c.size-50)/5*10
        for (i in 0 until side) for (vertical in 0..1) {
            var run=0
            var previous=false
            var pattern=0
            for(j in 0 until side) {
                val k=if(vertical==1) j*side+i else i*side+j
                val v=c[k]
                run=if (v==previous) run+1 else 1
                if (run==5) penalty+=3 else if (run>5) penalty++
                previous=v
                pattern=((pattern shl 1) and 2047) or if (v) 1 else 0
                if(j>=10 && (pattern==0x05d || pattern==0x5d0)) penalty+=40
                if(vertical==0 && i>0 && j>0 && v==c[k-1] && v==c[k-side] && v==c[k-side-1]) penalty+=3
            }
        }
        return penalty
    }

    fun matrix(text:String): BooleanArray {
        val data=words(text)
        val fixed=BooleanArray(side*side)
        val image=BooleanArray(fixed.size)
        fun set(x:Int,y:Int,dark:Boolean) {
            if (x !in 0 until side || y !in 0 until side) return
            fixed[y*side+x]=true
            image[y*side+x]=dark
        }
        for (n in 0 until side) { set(6,n,n%2==0);set(n,6,n%2==0) }
        for ((x,y) in listOf(3 to 3,3 to 37,37 to 3))
            for (i in -4..4) for (j in -4..4) set(x+i,y+j,max(abs(i),abs(j)) in listOf(0,1,3))
        for (i in -2..2) for (j in -2..2) set(34+i,34+j,max(abs(i),abs(j))!=1)
        set(8,33,true)
        var best=Int.MAX_VALUE
        var output=BooleanArray(0)
        for (mask in 0..7) {
            for (n in 0 until 15) {
                val dark=(format[mask] shr n) and 1==1
                when {
                    n<6 -> set(8,n,dark)
                    n<8 -> set(8,n+1,dark)
                    n==8 -> set(7,8,dark)
                    else -> set(14-n,8,dark)
                }
                if (n<=7) set(40-n,8,dark) else set(8,26+n,dark)
            }
            val candidate=image.copyOf()
            var bit=0
            var x=40
            var up=true
            while (x>0) {
                if (x==6) x--
                for(j in 0..40) for (col in x downTo x-1) {
                    val y=if (up) 40-j else j
                    val k=y*side+col
                    if (fixed[k]) continue
                    val black=bit<1376 && (data[bit/8] shr (7-bit%8)) and 1!=0
                    candidate[k]=black xor invert(mask,y,col)
                    bit++
                }
                up=!up
                x-=2
            }
            check(bit==1383)
            val score=score(candidate)
            if(score<best) { best=score;output=candidate }
        }
        return output
    }
}

internal fun emergencyText(p:Profile,fix:Geo?,name:Boolean,contact:Boolean,medical:Boolean,location:Boolean,
    note:String):String=buildList {
    if(name && p.name.isNotBlank()) add(p.name)
    if(contact && p.emergency.isNotBlank()) add("Kontak "+p.emergency)
    if(medical && p.medical.isNotBlank()) add("Medis "+p.medical)
    if(location && fix!=null && fix.valid() && fix.time>0) {
        add("GPS terakhir "+coords(fix))
        add(dateText(fix.time,"dd-MM-yy HH:mm Z"))
    }
    if(note.isNotBlank()) add(note.trim())
}.joinToString("\n")
