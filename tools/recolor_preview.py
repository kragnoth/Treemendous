from PIL import Image,ImageDraw,ImageFont
import argparse,os
ap=argparse.ArgumentParser(description='Preview sheet of every door and trapdoor design in every wood. Same algorithm as WoodStyleSprites.java.')
ap.add_argument('--vanilla',required=True);ap.add_argument('--out',default='recolor_preview.png');args=ap.parse_args()
V=args.vanilla+'/assets/minecraft/textures/';O=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../src/main/resources/assets/treemendous/textures/')
VW='oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak bamboo crimson warped'.split()
OW='alder ash aspen banyan blackthorn cedar ebony elder hazel hemlock ironwood olive poplar rowan silverbell willow yew'.split()
def L(p):return Image.open(p).convert('RGBA')
def px(im):return list(im.get_flattened_data())
lum=lambda c:.299*c[0]+.587*c[1]+.114*c[2]
def nrm(c):s=max(1,sum(c[:3]));return tuple(v/s for v in c[:3])
def plank(w):return px(L((V if w in VW else O)+'block/%s_planks.png'%w).crop((0,0,16,16)))
def ramp(w,n=8):
    s=sorted(plank(w),key=lum);k=len(s);out=[]
    for i in range(n):
        a=s[i*k//n:(i+1)*k//n];out.append(tuple(sum(c[j] for c in a)/len(a) for j in range(3)))
    return out
def hsv(c):
    hi,lo=max(c[:3]),min(c[:3]);d=hi-lo
    if d==0:return 0,0.
    r,g,b=c[:3];h=(60*((g-b)/d)%360) if hi==r else 60*((b-r)/d)+120 if hi==g else 60*((r-g)/d)+240
    return h%360,d/hi
def mask(im,style,th):
    """True = wood. Everything is relative to the design's own planks, so it carries over to resource packs."""
    p=plank(style);m=tuple(sum(c[j] for c in p)/len(p) for j in range(3));H,S=hsv(m);ls=[lum(c) for c in p];lo,hi=min(ls),max(ls)
    r=[]
    for c in px(im):
        if c[3]<10:r.append(None);continue
        h,s=hsv(c);l=lum(c);dh=abs((h-H+180)%360-180)
        if S<.15: hard=l<.62*lo                                   # near-white wood: fittings are the dark parts
        else:
            hard=(s<.45*S and l>30 and (l<hi*1.05 or s<.12)) or (l>hi*1.12 and s<.62*S) or (dh>32 and s>.25 and l>30) or (l>hi*1.45 and dh>9)
        r.append(not hard)
    return r
def recolor(im,style,rp,th):
    m=mask(im,style,th);P=px(im);ls=sorted(lum(c) for c,w in zip(P,m) if w)
    if not ls:return im
    lo,hi=ls[int(.02*(len(ls)-1))],ls[int(.98*(len(ls)-1))];o=[]
    for c,w in zip(P,m):
        if not w:o.append(c);continue
        t=(lum(c)-lo)/max(1,hi-lo);n=len(rp)-1
        if t<=0:f=1+max(t,-1)*.45;q=[v*f*.92 for v in rp[0]]
        elif t>=1:q=[v+(255-v)*min(t-1,1)*.4 for v in rp[n]]
        else:
            i=min(int(t*n),n-1);f=t*n-i;q=[a+(b-a)*f for a,b in zip(rp[i],rp[i+1])]
        o.append(tuple(int(max(0,min(255,v))) for v in q)+(c[3],))
    r=Image.new('RGBA',im.size);r.putdata(o);return r
def door(s,f=lambda i:i):
    r=Image.new('RGBA',(16,32));r.paste(f(L(V+'block/%s_door_top.png'%s)),(0,0));r.paste(f(L(V+'block/%s_door_bottom.png'%s)),(0,16));return r
if __name__=='__main__':
    S=3;W=OW+VW;im=Image.new('RGB',(100+12*62,14+len(W)*154),(92,112,142));d=ImageDraw.Draw(im);F=ImageFont.load_default(12)
    def put(t,x,y):t=t.resize((t.width*S,t.height*S),0);im.paste(t,(x,y),t)
    for i,s in enumerate(VW):
        d.text((100+i*62,0),s[:9],font=F);T=L(V+'block/%s_trapdoor.png'%s)
        for j,w in enumerate(W):
            y=14+j*154;f=(lambda k:k) if w==s else (lambda k:recolor(k,s,ramp(w),0))
            put(door(s,f),100+i*62,y);put(f(T),100+i*62,y+100);d.text((4,y+60),w,font=F)
    im.save(args.out)
