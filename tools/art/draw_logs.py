#!/usr/bin/env python3
"""Draws original 16x16 log art (log, log_top, stripped_log, stripped_log_top) for every wood.
Usage: python3 draw_logs.py --out <dir>     -> <dir>/textures/block/*.png
Feed <dir> to gen_woods.py with --existing to keep these on a re-run."""
import argparse, math, os, random
from PIL import Image
N=16; TAU=2*math.pi
H=lambda s:tuple(int(s[i:i+2],16) for i in(0,2,4))
R=lambda s:[H(c) for c in s.split()]

# ---- helpers: every field is periodic, so all textures tile
def noise(seed,cx,cy):
    """smooth periodic value noise with cx * cy cells per tile"""
    r=random.Random(seed); g=[[r.random() for _ in range(cx)] for _ in range(cy)]
    def f(x,y):
        u=(x%N)*cx/N; v=(y%N)*cy/N; i,j=int(u),int(v); a,b=u-i,v-j
        a=a*a*(3-2*a); b=b*b*(3-2*b)
        p=lambda q,w:g[w%cy][q%cx]
        return (p(i,j)*(1-a)+p(i+1,j)*a)*(1-b)+(p(i,j+1)*(1-a)+p(i+1,j+1)*a)*b
    return f
wrap=lambda d:(d+N/2)%N-N/2
def plates(ps,x,y,lean=0):
    """rounded bark plates (cx,cy,halfw,halfh), lit from the upper left"""
    best=-.35
    for cx,cy,w,h in ps:
        dy=wrap(y-cy); dx=wrap(x-cx-lean*dy)
        e=(abs(dx)/w)**2.6+(abs(dy)/h)**2.6
        if e<1: best=max(best,.62+.38*(1-e)-.20*dx/w-.16*dy/h)
    return best
def ridges(rs,x,y):
    """winding ridges (x0,amp,freq,phase,halfw); later ones overlap earlier ones"""
    v=-.3
    for x0,a,f,p,w in rs:
        dx=wrap(x-x0-a*math.sin(TAU*f*y/N+p))/w
        if abs(dx)<1: v=.95-.55*abs(dx+.25)-.25*dx
    return v

def alder(x,y):
    return plates([(1.5,3,2.2,3.4),(5.8,6.5,2.3,3.9),(10,2.5,2.2,3.2),(14,6.8,2.1,3.6),
                   (2,10.8,2.3,3.9),(6,14.2,2.3,3.4),(10.2,9.8,2.4,3.8),(14.2,14.3,2.2,3.5)],x,y)
def ash(x,y):
    # two crossing families of winding ridges: narrow interlaced furrows, no big dark diamond to repeat up the trunk
    v=-.3
    for s in(1,-1):
        for k in(0,5.33,10.67):
            dx=wrap(x-k-s*1.5*math.sin(TAU*y/N+k))/1.6
            if abs(dx)<1: v=max(v,.9-.4*abs(dx)-.2*dx+(.08 if s>0 else 0))
    return v
def aspen(x,y): return .55+.12*math.cos(TAU*(x-5)/N+.5*math.sin(TAU*y/N))   # smooth: one broad vertical sheen
def ironwood(x,y):
    # muscle-like flutes under a tight upright grain
    return .5+.16*math.sin(TAU*(2*x+1.2*math.sin(TAU*y/N))/N)+.10*math.cos(TAU*(5*x)/N+1.3*math.sin(TAU*y/N))
def olive(x,y):
    # gnarled: thick strands that swell and pinch as they wind up the trunk
    v=-.3
    for x0,p in((1,0),(5,2.6),(9,.9),(13,3.9)):
        w=1.6+.6*math.sin(TAU*y/N*2+p*2); dx=wrap(x-x0-1.1*math.sin(TAU*y/N+p))/w
        if abs(dx)<1: v=max(v,.95-.4*abs(dx)-.25*dx)
    return v
def silverbell(x,y):
    v=0
    for i in range(5):   # pale stripes wandering up a grey-brown trunk
        dx=wrap(x-N*i/5-.7*math.sin(TAU*y/N+i*2.1)); v=max(v,1-abs(dx)/1.5)
    return v
def banyan(x,y):
    return ridges([(1,1.0,1,0,2.3),(9,1.2,1,2,2.2),(13,1.0,1,4,2.4),(5,1.7,1,1,2.6),(11,2.2,1,5.2,1.6)],x,y)
def blackthorn(x,y):
    return plates([(2,2,1.7,4.2),(6,7,1.8,4.4),(10,1.5,1.7,4.3),(14,8,1.7,4.6),
                   (2.5,11,1.6,4.2),(6.5,15.5,1.7,3.6),(10.5,10.5,1.8,4.4),(13.8,15.8,1.6,3.4)],x,y,lean=-.38)
def cedar(x,y):
    return ridges([(0,.7,1,0,1.7),(3,.8,1,.6,1.6),(6,.6,1,1.2,1.9),(9.3,.8,1,1.6,1.5),(12.6,.7,1,.5,1.8)],x,y)
def ebony(x,y):
    return plates([(1.5,1.5,2.4,2.2),(6.5,2,2.6,2.6),(11.7,1,2.6,2.1),(15,5,1.8,2.2),(3,6.4,2.7,2.5),(8.6,6.8,2.7,2.3),
                   (12.6,9.6,2.5,2.3),(1,11,2.4,2.3),(6,11.4,2.5,2.4),(10.3,13.7,2.4,2),(14.6,13.6,1.9,1.8),(3.6,14.9,1.6,1.3)],x,y)
def elder(x,y):
    v=-.3
    for x0,p in((1,0),(5,2.4),(9.2,.8),(13,3.6)):
        w=1.55+.65*math.sin(TAU*y/N*2+p*2); dx=wrap(x-x0-1.25*math.sin(TAU*y/N+p))/w
        if abs(dx)<1: v=max(v,.95-.4*abs(dx)-.25*dx)
    return v
def hazel(x,y):
    # satin bark: soft vertical sheen, slightly wavy
    return .55+.10*math.cos(TAU*(2*x-5)/N+.8*math.sin(TAU*y/N))
def hemlock(x,y):
    best=-.3
    for cx,cy,w,h in((2,2,2.6,5),(8,4,3,5.4),(13.4,1,2.7,5),(4.8,10.5,2.9,5),(11,11.5,2.8,5.2),(15.6,9.5,2.2,4.6)):
        dy=wrap(y-cy); dx=wrap(x-cx); ww=w*(1 if dy<h*.35 else max(.3,1-(dy/h-.35)*1.1))   # shingle, tapering down
        if abs(dx)<ww and abs(dy)<h: best=max(best,.7-.25*dx/ww+.22*dy/h-.15*(abs(dx)/ww)**3)
    return best
def poplar(x,y):
    # pale trunk with shallow wandering vertical furrows
    v=.62
    for x0,p in((2.5,0),(8,2.1),(13,4)):
        dx=abs(wrap(x-x0-1.1*math.sin(TAU*y/N+p))); v-=.26*max(0,1-dx/1.5)*(.55+.45*math.sin(TAU*y/N*2+p*3))
    return v
def rowan(x,y):
    # smooth silver bark: vertical sheen; the lenticels are separate marks
    return .55+.09*math.cos(TAU*(2*x-3)/N+.7*math.sin(TAU*y/N+1))
def willow(x,y):
    # broad ridges twisting slowly up the trunk (shift 4px per tile, so it still tiles)
    v=-.3
    for k,(p,w) in enumerate(((0,1.9),(1.3,1.7),(2.9,2.0),(4.4,1.75))):
        dx=wrap(x-4*k-y/4-.8*math.sin(TAU*y/N+p))/w
        if abs(dx)<1: v=max(v,.95-.5*abs(dx+.2)-.2*dx)
    return v
def yew(x,y):
    return ridges([(1,.9,1,.3,2.0),(5.3,.8,1,.8,1.9),(9.5,.9,1,.2,2.0),(13.4,.8,1,.6,2.0)],x,y)

# marks: list of (pixels, tone or 'a'/'b' accent)
dash=lambda x,y,n:[(x+i,y) for i in range(n)]
def lent(x,y,f=1): return [([(x-f,y),(x,y),(x+f,y)],1),([(x,y+1)],1),([(x+f,y+1),(x,y-1)],2),([(x-f,y-1),(x-2*f,y)],3)]   # sunken scar
W={
# name: fn, 7 bark tones dark->light, (noise amount, cells x, cells y), tone shares, accents, marks, wood ramp, heartwood
'alder':(alder,R('2b2426 3d3331 51453f 67594e 7d6e5f 938472 a99a86'),(.35,8,4),(13,15,19,22,18,9,4),R('86563c'),
   [(dash(1,2,2),'a'),(dash(9,9,2),'a'),(dash(13,14,1),'a')],R('7a4a2c 96603a b0774a c48a58 d49d6a'),0),
'banyan':(banyan,R('2b2a2a 413f3e 595653 726e68 8a857c a29c91 b9b3a6'),(.22,8,3),(10,13,18,22,20,12,5),R('5c6b3a'),
   [([(3,12),(3,13)],'a'),([(8,4),(8,5)],'a')],R('6b5a33 85703f 9c8650 b39c62 c6b075'),0),
'blackthorn':(blackthorn,R('16131c 211c28 2e2735 3c3342 4b4150 5d5160 74667a'),(.30,8,4),(16,18,20,20,15,8,3),R('7d8a76 5f6e60'),
   [([(6,5)],'a'),([(5,6),(6,6)],'b'),([(13,11)],'a'),([(13,12)],'b')],R('2e2024 3f2c31 523a3e 664a4b 7a5b58'),1),
'cedar':(cedar,R('33191a 4a2521 63332a 7c4335 955642 ad6c52 c48667'),(.42,16,3),(11,15,20,22,17,10,5),[],[],R('7f3f2a 97503a ab6246 be7655 cf8a66'),1),
'ebony':(ebony,R('0f0d11 18161a 222024 2d2a2e 39363a 48454a 5b575e'),(.25,8,8),(16,18,21,20,14,8,3),R('4a3426'),
   [([(4,4),(9,4)],'a'),([(10,11),(3,13)],'a')],R('1d1a1b 2a2527 383133 473f40 574d4d'),1),
'elder':(elder,R('3a322c 50463b 695d4d 837660 9c8e75 b3a68a c8bca0'),(.22,8,4),(12,14,18,22,18,11,5),R('6f7a42 868f55'),
   [([(3,3),(3,4)],'a'),([(11,8),(11,9)],'a'),([(7,13)],'b')],R('8d8068 a09378 b3a68a c4b99d d3c9ae'),0),
'hazel':(hazel,R('3f2a22 5a3d2c 755138 8f6745 a67d55 bb9468 cfab80'),(.34,8,3),(2,9,21,30,24,11,3),R('d3b384'),
   [(dash(2,2,2),1),([(3,1)],'a'),(dash(9,5,3),1),(dash(10,4,1),'a'),(dash(5,9,2),1),(dash(13,11,2),1),([(13,10)],'a'),(dash(8,13,2),1),([(1,14)],2)],R('9a6b36 b37f42 c8934e d9a65e e6b872'),0),
'hemlock':(hemlock,R('2a2224 3d3130 52433d 69584d 81705f 988772 ae9e87'),(.30,8,4),(14,15,20,22,17,9,3),R('7a4632'),
   [([(5,5),(5,6)],'a'),([(10,1),(10,2)],'a'),([(1,12),(1,13)],'a')],R('5d5a43 716d52 868260 9b976f b0ab80'),0),
'poplar':(poplar,R('3b3a37 5c5a52 86836f a5a28a bdba9f d0cdb2 e1dec5'),(.30,8,3),(0,3,12,24,31,22,8),[],
   [([(4,3),(5,3)],1),([(6,3),(4,2)],3),([(11,8),(12,8),(13,8)],1),([(10,8),(12,9),(13,9)],2),([(6,13),(7,13)],2),([(1,10)],3)],R('bba46a cdb97c ddcb8f e9dba3 f2e6b8'),0),
'rowan':(rowan,R('3c3338 554a4e 6f6365 897d7c a19694 b7adaa cbc3bf'),(.34,8,3),(1,7,20,32,26,11,3),[],
   [(dash(3,2,3),1),(dash(3,1,2),5),(dash(10,5,2),1),(dash(6,9,2),1),(dash(12,11,3),1),(dash(12,10,2),5),(dash(1,13,2),1),([(8,14)],1)],R('6e3a30 85483b 9c574a b0685a c27b6b'),1),
'willow':(willow,R('2c2a22 403d2d 57533b 706b4b 89835c a09a70 b6b087'),(.32,8,5),(15,15,18,20,17,11,4),R('66733a 7f8c4a'),
   [([(2,6),(2,7),(3,8)],'a'),([(10,1),(10,2)],'a'),([(6,12),(6,13)],'b')],R('8f9460 a3a971 b6bc84 c8cd98 d8dcaa'),0),
}

# Newer barks, kept to vanilla's 5-7 colours a texture: the tones are used as given and nothing is blended in.
def scar(x,y,n=3): return [(dash(x-1,y,n),'75766a'),(dash(x,y+1,n-2),'9a9b89'),([(x-2,y-1),(x+n-1,y-1)],1),(dash(x-1,y-1,n),1)]   # where a limb dropped off, healed over
FEW={
# name: fn, 6 bark tones dark->light, seed, (noise amount, cells x, cells y), tone shares, marks, wood ramp, heartwood
'ash':(ash,R('55534c 656259 757166 858174 959082 a59f8f'),2,(.25,8,4),(12,20,25,22,14,7),[],R('8b7d5d a89a76 bdae8a cbbd99 d8ccab'),0),
'aspen':(aspen,R('4a4a42 a9ab98 c3c5b0 d3d5c2 e0e2d2 ebece0'),11,(.25,6,3),(0,2,22,34,28,14),
   scar(10,5)+[(dash(2,2,3),1),(dash(5,9,2),1),(dash(12,12,3),1),(dash(3,14,2),1)],R('b3aa97 c6beaa d5cdba e1dac9 ece7d9'),0),
'ironwood':(ironwood,R('1d1a1c 282427 332e31 3f393b 4c4546 5b5352'),6,(.55,16,3),(12,22,26,21,13,6),[],R('7c6050 947461 aa8973 bd9d86 cfb39c'),0),
'olive':(olive,R('43423b 545248 656257 787467 8c8777 a09a88'),4,(.30,8,4),(14,18,24,22,14,8),[],R('76531f 906a29 a87f36 bc9347 cfa95f'),0),
'silverbell':(silverbell,R('4f4540 625650 766a61 8b7e73 a39788 bcb09f'),14,(.42,16,3),(11,23,26,19,13,8),[],R('6f6265 857679 99898b ac9c9d beafaf'),0),
'yew':(yew,R('40252a 52302f 643b37 754840 86564a 976656'),12,(.45,8,3),(12,20,24,22,14,8),
   [([(6,2),(6,3),(6,4)],'9c5a42'),([(14,10),(14,11),(13,11)],'9c5a42')],R('744529 8f5a35 a86f42 bc8651 cf9d68'),1),
}

# ---- more faces of the same bark, picked at random per block (gen_woods.py writes the blockstates)
# Aspen's scars are placed by hand. The others get FACES: the pattern bends differently inside the tile and the marks move.
VARIANTS={'aspen':{'plain':[(dash(8,3,3),1),(dash(1,7,2),1),(dash(11,10,2),1),(dash(5,13,3),1)],
                   'scarred':scar(3,9,4)+[(dash(9,2,2),1),(dash(12,6,3),1),(dash(10,13,3),1)]}}
FACES=('b','c')

def quant(field,shares):
    """equal-histogram quantise: guarantees a balanced light/dark mix"""
    o=sorted(field,key=lambda k:(field[k],k)); t={}; i=0; tot=sum(shares); acc=0
    for lvl,s in enumerate(shares):
        acc+=s; e=round(len(o)*acc/tot)
        for k in o[i:e]: t[k]=lvl
        i=e
    return t
def clean(t):
    """remove single-pixel speckle"""
    n=dict(t)
    for (x,y),v in t.items():
        nb=[t[(x+a)%N,(y+b)%N] for a,b in((0,1),(0,-1),(1,0),(-1,0))]
        if min(abs(v-q) for q in nb)>=2: n[x,y]=sorted(nb)[1 if v<nb[0] else 2]
    return n
def mix(a,b,f): return tuple(round(p+(q-p)*f) for p,q in zip(a,b))
def edge(k): return min(k[0],k[1],N-1-k[0],N-1-k[1])
def faces(name,out,full,amt,f,t,pal,marks):
    """The outer ring of pixels stays as it is, so any face joins any other, above or beside."""
    order=sorted(f,key=lambda k:f[k]); levels=sorted(t.values()); cuts=[f[k] for k in order]
    def level(v):
        import bisect
        return levels[min(255,bisect.bisect_left(cuts,v))]
    for face in FACES:
        r=random.Random(name+face); bx=noise(r.randrange(9999),2,3); by=noise(r.randrange(9999),2,2); g=noise(r.randrange(9999),8,5)
        def field(x,y):
            w=min(1,edge((x,y))/3)
            return full(x+w*4*(bx(x,y)-.5),y+w*9*(by(x,y)-.5))+w*amt*.35*(g(x,y)-.5)   # the edge is the normal face, grain and all
        v=clean(clean({k:t[k] if edge(k)<1 else level(field(*k)) for k in t}))
        I=img({k:t[k] if edge(k)<1 else v[k] for k in t},pal)
        for pts,c in marks:
            if face=='c' and r.random()<.35: continue   # some blocks carry fewer marks
            xs=[q[0] for q in pts]; ys=[q[1] for q in pts]
            if max(xs)-min(xs)>13 or max(ys)-min(ys)>13: continue
            dx=r.randint(1-min(xs),14-max(xs)); dy=r.randint(1-min(ys),14-max(ys))
            for x,y in pts: I.putpixel((x+dx,y+dy),(c if isinstance(c,tuple) else pal[c])+(255,))
        I.save(os.path.join(out,name+'_log_'+face+'.png'))
def img(t,pal):
    im=Image.new('RGBA',(N,N)); [im.putpixel(k,pal[v]+(255,)) for k,v in t.items()]; return im

def make(name,out):
    if name in FEW:
        fn,bark,sd,(amt,cx,cy),shares,marks,wood,heart=FEW[name]; acc=[]
        n1=noise(sd,cx,cy); n2=noise(sd+7,16,6); seed=sum(map(ord,name))
        full=lambda x,y:fn(x,y)+amt*(n1(x,y)-.5)+amt*.5*(n2(x,y)-.5)
        f={(x,y):full(x,y) for x in range(N) for y in range(N)}
        t=clean(clean(quant(f,shares))); L=img(t,bark)
        for v,m in VARIANTS.get(name,{}).items():
            I=L.copy()
            for p,c in m:
                for x,y in p: I.putpixel((x%N,y%N),(H(c) if isinstance(c,str) else bark[c])+(255,))
            I.save(os.path.join(out,name+'_log_'+v+'.png'))
        marks=[(p,H(c) if isinstance(c,str) else c) for p,c in marks]
        if name not in VARIANTS: faces(name,out,full,amt,f,t,bark,marks)
        return finish(name,out,f,L,bark,marks,wood,heart,seed)
    fn,bark,(amt,cx,cy),shares,acc,marks,wood,heart=W[name]
    m=mix(bark[3],bark[4],.5); bark=[mix(c,m,k) for c,k in zip(bark,(.26,.18,.08,0,0,.10,.20) if name in('ebony','blackthorn') else (.50,.40,.24,.06,.06,.26,.40) if name in('rowan','hazel','poplar') else (.42,.32,.18,.05,.05,.22,.34))]   # keep contrast in the range good mods use
    seed=sum(map(ord,name)); n1=noise(seed,cx,cy); n2=noise(seed+7,16,6)
    full=lambda x,y:fn(x,y)+amt*(n1(x,y)-.5)+amt*.55*(n2(x,y)-.5)
    f={(x,y):full(x,y) for x in range(N) for y in range(N)}
    t=clean(quant(f,shares)); L=img(t,bark)
    marks=[(p,acc['abc'.index(c)] if isinstance(c,str) else c) for p,c in marks]
    faces(name,out,full,amt,f,t,bark,marks)
    finish(name,out,f,L,bark,marks,wood,heart,seed)

def finish(name,out,f,L,bark,marks,wood,heart,seed):
    """marks on the bark, then the stripped log and both end grains"""
    for pts,c in marks:
        col=c if isinstance(c,tuple) else bark[c]
        for x,y in pts: L.putpixel((x%N,y%N),col+(255,))
    # stripped: soft vertical grain that faintly echoes the bark relief
    g1=noise(seed+1,16,2); g2=noise(seed+2,8,3)
    lo=min(f.values()); hi=max(f.values())
    s={k:.40*(f[k]-lo)/(hi-lo)+.75*g1(*k)+.55*g2(*k) for k in f}
    mid=[wood[1],mix(wood[1],wood[2],.5),wood[2],mix(wood[2],wood[3],.5),wood[3],wood[4]]
    S=img(clean(quant(s,(6,15,25,27,19,8))),mid)
    # end grain: square rings (vanilla convention), heartwood tint, broken ring edges
    rn=random.Random(seed+3)
    core=[mix(c,wood[0],.34) if heart else c for c in wood]
    def rings(border):
        im=Image.new('RGBA',(N,N))
        for x in range(N):
            for y in range(N):
                d=min(x,y,15-x,15-y); corner=min(x,15-x)==min(y,15-y)
                ramp=core if d>=4 else wood
                c=ramp[{1:4,2:3,3:4,4:2,5:3,6:1,7:3}.get(d,3)]
                if d in(1,3,5) and rn.random()<.20: c=ramp[3 if d!=5 else 2]
                if d in(2,4,6) and (rn.random()<.14 or corner and rn.random()<.4): c=ramp[{2:4,4:3,6:2}[d]]
                if d==0: c=border(x,y)
                im.putpixel((x,y),c+(255,))
        return im
    # bark rim samples the side texture so the top edge lines up with the log below it
    def rim(x,y):
        c=L.getpixel(((x if y in(0,15) else y),0 if y in (0,15) else 5))[:3]
        return mix(c,bark[1],.35)
    T=rings(rim)
    rn=random.Random(seed+3); ST=rings(lambda x,y:mid[1] if (x*7+y*5+seed)%5 else mid[0])
    for im,nm in((L,name+'_log'),(T,name+'_log_top'),(S,'stripped_%s_log'%name),(ST,'stripped_%s_log_top'%name)):
        im.save(os.path.join(out,nm+'.png'))
if __name__=='__main__':
    a=argparse.ArgumentParser(); a.add_argument('--out',default='logs'); o=os.path.join(a.parse_args().out,'textures','block')
    os.makedirs(o,exist_ok=True)
    for w in (*W,*FEW): make(w,o)
