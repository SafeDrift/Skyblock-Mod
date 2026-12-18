"""Bounded decoder for official API base64/gzip NBT. No external dependency."""
import io,struct,base64,gzip
def decode(value):
    if isinstance(value,dict):value=value.get('data')
    if not isinstance(value,str) or len(value)>3_000_000:raise ValueError('invalid NBT')
    with gzip.GzipFile(fileobj=io.BytesIO(base64.b64decode(value,validate=True))) as f:raw=f.read(4_000_001)
    if len(raw)>4_000_000:raise ValueError('NBT too large')
    r=io.BytesIO(raw);nodes=0
    def read(n):
        if n<0 or n>4_000_000:raise ValueError('size')
        b=r.read(n)
        if len(b)!=n:raise ValueError('truncated NBT')
        return b
    def num(fmt):return struct.unpack('>'+fmt,read(struct.calcsize('>'+fmt)))[0]
    def string():return read(num('H')).decode('utf-8','replace')
    def payload(t,depth):
        nonlocal nodes
        nodes+=1
        if nodes>100000 or depth>48:raise ValueError('NBT complexity')
        if t in (1,2,3,4,5,6):return num({1:'b',2:'h',3:'i',4:'q',5:'f',6:'d'}[t])
        if t==8:return string()
        if t in (7,11,12):return read(num('i')*{7:1,11:4,12:8}[t])
        if t==9:
            k=num('B');count=num('i')
            if not 0<=count<=100000 or (k==0 and count):raise ValueError('invalid list')
            return [payload(k,depth+1) for _ in range(count)]
        if t==10:
            out={}
            while True:
                k=num('B')
                if k==0:return out
                name=string();out[name]=payload(k,depth+1)
        raise ValueError('unknown NBT type')
    if num('B')!=10:raise ValueError('invalid root')
    string();return payload(10,0)
