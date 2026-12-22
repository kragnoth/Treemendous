#!/usr/bin/env python3
"""Original species-specific 16x16 leaves. Usage: python3 draw_leaves.py --out <dir>
Writes <wood>_leaves.png (foliage only; the game tints it partly toward the biome's foliage colour) and, for species
with flowers or berries, <wood>_leaves_overlay.png holding just those, drawn untinted on top."""
import argparse,os,random
from PIL import Image
H=lambda s:tuple(int(s[i:i+2],16) for i in(0,2,4)); N=16
# stamps: (dx,dy,tone offset) ; tone 0..4 dark->light
S={
'round':[(0,0,1),(1,0,1),(0,1,1),(1,1,0),(2,1,0),(1,2,-1),(2,0,0),(0,2,0)],
'serr':[(1,0,1),(0,1,1),(1,1,0),(2,1,0),(1,2,0),(0,2,0),(1,3,-1)],
'pinnate':[(2,0,1),(1,1,1),(3,1,0),(2,2,-1),(0,2,1),(4,2,0),(1,3,0),(3,3,-1),(2,4,-1),(0,4,0),(4,4,0)],
'long':[(1,0,1),(1,1,1),(0,2,0),(1,2,0),(0,3,0),(0,4,-1),(0,5,-1)],
'long2':[(0,0,1),(0,1,0),(1,2,0),(1,3,0),(1,4,-1)],
'oval':[(1,0,1),(0,1,1),(1,1,1),(2,1,0),(0,2,0),(1,2,0),(2,2,-1),(1,3,-1)],
'big':[(1,0,1),(2,0,1),(0,1,1),(1,1,0),(2,1,1),(3,1,0),(0,2,0),(1,2,1),(2,2,0),(3,2,-1),(1,3,0),(2,3,-1)],
'tri':[(1,0,1),(0,1,1),(1,1,1),(2,1,0),(1,2,-1)],
'tier':[(0,1,1),(1,0,1),(2,1,1),(3,0,0),(4,1,1),(5,1,0),(1,2,-1),(3,2,-1),(5,2,-1)],
'fan':[(2,0,1),(1,1,1),(2,1,0),(3,1,1),(0,2,1),(2,2,-1),(4,2,0),(1,3,0),(3,3,0),(2,4,-1)],
'needle':[(0,0,1),(1,1,0),(2,0,1),(1,2,-1),(3,1,0),(0,2,0),(2,3,-1)],
'tiny':[(0,0,1),(1,0,0),(0,1,-1)],
}
berry=lambda a,b:[(0,0,a),(1,0,a),(0,1,a),(1,1,b)]
L={ # stamps, fill share, ramp, extras (colour cluster, count)
'alder':(['round','serr'],.80,'22391f 2f5029 3f6a33 53843f 6f9f52',[(berry('5a4031','3d2b24')[:3],2)]),
'ash':(['pinnate'],.72,'35502b 48693a 5e864a 78a35c 99bf76',[]),
'aspen':(['tri','round'],.72,'527a34 6b9a42 86b554 a3c96c c4de94',[]),
'banyan':(['big'],.86,'183d26 235433 2f6e41 40894f 63a968',[]),
'blackthorn':(['tiny','tiny','serr'],.66,'27352c 37493a 4a6049 5f785a 7b9270',[([(1,0,'f3eef0'),(0,1,'f3eef0'),(1,1,'e3c86f'),(2,1,'f3eef0'),(1,2,'d8ccd6')],3)]),
'cedar':(['fan'],.80,'1d3624 2f5236 47714a 6c955f 9cbb82',[]),
'ebony':(['oval'],.84,'17321f 21472b 2e5f39 3f784a 6b9f6c',[]),
'elder':(['pinnate','serr'],.76,'3a5828 507335 698f43 85aa53 a5c66d',[([(1,0,'f7f2dc'),(3,0,'f7f2dc'),(0,1,'f7f2dc'),(2,1,'e6ddb8'),(4,1,'f7f2dc'),(1,2,'e6ddb8'),(3,2,'e6ddb8')],2)]),
'hazel':(['round','serr','round'],.86,'50682a 627d30 758f36 90a946 b0c561',[([(0,0,'d9c25a'),(0,1,'c4a944'),(0,2,'a88c38')],2)]),
'hemlock':(['tier'],.80,'152a1a 253f28 3a5d37 587d49 88a567',[]),
'ironwood':(['oval','big'],.82,'17362f 214d40 2f6650 468165 6da387',[]),
'olive':(['long2','long2','long'],.70,'42523c 5a6c4e 748764 91a382 b5c2a5',[([(0,0,'6a5870'),(1,0,'463a4e'),(0,1,'463a4e'),(1,1,'2f2736')],3)]),
'poplar':(['tri'],.72,'5c6d25 7b8d2e 9dac39 bcc64b d9df72',[]),
'rowan':(['pinnate'],.74,'30502a 416a34 568640 6fa250 91bd6b',[(berry('d8432b','9f2a22')+[(2,1,'d8432b'),(1,-1,'ee6a3c')],3)]),
'silverbell':(['oval','serr'],.74,'34543a 477146 5f8c52 7ba869 9cc488',[([(0,0,'f9f5f3'),(1,0,'f1e3e6'),(0,1,'f9f5f3'),(1,1,'e3cbd2'),(0,2,'e3cbd2')],3)]),
'willow':(['long','long2','long'],.70,'4a6432 617f3f 7b9b50 97b566 b7cf86',[]),
'yew':(['needle'],.86,'142a1c 1d3c26 295234 376943 528659',[([(0,0,'cf3b35'),(1,0,'a32a2c')],2)]),
}
def make(n,out):
    st,fill,ramp,ex=L[n]; ramp=[H(c) for c in ramp.split()]; r=random.Random(n+'v2'); g={}
    def put(base,frac):
        want=frac*256; tries=0
        while sum(1 for v in g.values())<want and tries<400:
            tries+=1; stamp(base)
    def stamp(base):
        # best of several candidate spots: prefer the emptiest, for even coverage
        best=None
        for _ in range(7):
            x,y=r.randrange(N),r.randrange(N); s=S[r.choice(st)]; fl=r.random()<.5 and s is not S['big']
            m=max(q[0] for q in s); pts=[((x+(m-a if fl else a))%N,(y+b)%N,t) for a,b,t in s]
            k=sum((g.get((a,b),-1)+1 if base<2 or (a,b) in g else 4) for a,b,_ in pts)/len(pts)
            if best is None or k<best[0]: best=(k,pts)
        for a,b,t in best[1]:
            if base<2 or (a,b) in g: g[a,b]=max(0,min(4,base+t))   # top layers never fill the gaps
    put(0,fill*.55); put(1,fill*.92)
    size=sum(len(S[s]) for s in st)/len(st)
    for _ in range(round((150 if n not in('hemlock','cedar') else 120)/size)): stamp(2)
    for _ in range(round((70 if n not in('hemlock','cedar') else 95)/size)): stamp(3)
    # guarantee see-through gaps
    im=Image.new('RGBA',(N,N))
    for k in [k for k in g if g[k]==0]:
        if r.random()<.25: del g[k]
    for k,v in g.items(): im.putpixel(k,ramp[v]+(255,))
    ov=Image.new('RGBA',(N,N))
    for sh,c in ex:
        for i in range(c):
            x=(3+i*(N//c)+r.randrange(3))%N; y=(2+i*7+r.randrange(3))%N
            for a,b,col in sh: ov.putpixel(((x+a)%N,(y+b)%N),H(col)+(255,))
    im.save(os.path.join(out,n+'_leaves.png'))
    if ex: ov.save(os.path.join(out,n+'_leaves_overlay.png'))
    return sum(1 for a in im.getchannel('A').get_flattened_data() if a)/256
if __name__=='__main__':
    a=argparse.ArgumentParser();a.add_argument('--out',default='leaves');o=os.path.join(a.parse_args().out,'textures','block');os.makedirs(o,exist_ok=True)
    print({n:round(make(n,o),2) for n in L})
