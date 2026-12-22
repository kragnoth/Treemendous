#!/usr/bin/env python3
"""Generates <wood>_branch, <wood>_leafy_branch and <wood>_twigs for the mod woods and 9 vanilla woods.
Usage: python3 gen_branches.py --vanilla <dir with assets/minecraft> --pack <dir with assets/<modid>> --modid treemendous
Reads log/leaf textures from the pack, writes models/blockstates/items/textures/lang/data back into it. Run last."""
import argparse,json,os,random
from PIL import Image
ap=argparse.ArgumentParser();ap.add_argument('--vanilla',required=True);ap.add_argument('--pack',required=True);ap.add_argument('--modid',default='treemendous')
a=ap.parse_args();NS=a.modid;A=os.path.join(a.pack,'assets',NS);D=os.path.join(a.pack,'data');VT=os.path.join(a.vanilla,'assets/minecraft/textures/block')
MOD='alder ash aspen banyan blackthorn cedar ebony elder hazel hemlock ironwood olive poplar rowan silverbell willow yew'.split()
# vanilla leaves that are greyscale + tinted; item tint constants match vanilla's own item definitions
TINT={'oak':-12012264,'jungle':-12012264,'acacia':-12012264,'dark_oak':-12012264,'spruce':-10380959,'birch':-8345771,'mangrove':-7158200}
VAN=['oak','spruce','birch','jungle','acacia','dark_oak','mangrove','cherry','pale_oak']
STYLE={'spruce':'conifer','hemlock':'conifer','cedar':'conifer','yew':'conifer','willow':'droop','mangrove':'broad'}
def w(root,path,o):
    p=os.path.join(root,path);os.makedirs(os.path.dirname(p),exist_ok=True);json.dump(o,open(p,'w'),indent=1)
DIRS=['north','east','south','west','up','down'];OPP=dict(north='south',south='north',east='west',west='east',up='down',down='up')
ROT=dict(north={},east={'y':90},south={'y':180},west={'y':270},up={'x':270},down={'x':90})

# ---- shared geometry. size s px; bark grain always runs along the branch
def tube(s,z0,z1):
    lo,hi=8-s/2,8+s/2; L=[lo,z0,hi,z1]
    f=lambda r:dict(uv=L,texture='#bark',**({'rotation':90} if r else {}))
    return {'from':[lo,lo,z0],'to':[hi,hi,z1],'faces':{'up':f(0),'down':f(0),'east':f(1),'west':f(1)}}
for s,n in((6,'branch'),(4,'thin_branch')):
    lo,hi=8-s/2,8+s/2; tx={'particle':'#bark'}
    w(A,'models/block/template_%s_straight.json'%n,dict(parent='minecraft:block/block',textures=tx,elements=[tube(s,0,16)]))   # 4 quads
    w(A,'models/block/template_%s_arm.json'%n,dict(parent='minecraft:block/block',textures=tx,elements=[tube(s,0,lo)]))         # 4 quads
    w(A,'models/block/template_%s_cap.json'%n,dict(parent='minecraft:block/block',textures=tx,elements=[
        {'from':[lo,lo,lo],'to':[hi,hi,hi],'faces':{'north':{'uv':[lo,lo,hi,hi],'texture':'#bark'}}}]))                          # 1 quad
def planes(tex,tint):
    f=lambda flip:dict(uv=[16,0,0,16] if flip else [0,0,16,16],texture=tex,**({'tintindex':0} if tint else {}))
    r={'origin':[8,8,8],'axis':'y','angle':45,'rescale':False}; S={'shade':False}
    return [{'from':[0,0,8],'to':[16,16,8],'rotation':r,**S,'faces':{'north':f(1),'south':f(0)}},
            {'from':[8,0,0],'to':[8,16,16],'rotation':r,**S,'faces':{'west':f(0),'east':f(1)}}]
w(A,'models/block/template_twigs.json',dict(parent='minecraft:block/block',textures={'particle':'#twig'},elements=planes('#twig',0)))
w(A,'models/block/template_twigs_tinted.json',dict(parent='minecraft:block/block',textures={'particle':'#twig'},elements=planes('#twig',0)+planes('#foliage',1)))
# our leaves: foliage tinted toward the biome (client/BiomeLeafTint), flowers and berries on an untinted second layer
def cube(tex,tint):
    return {'from':[0,0,0],'to':[16,16,16],'faces':{d:dict(uv=[0,0,16,16],texture=tex,cullface=d,**({'tintindex':0} if tint else {})) for d in DIRS}}
w(A,'models/block/template_leaves_overlay.json',dict(parent='minecraft:block/block',textures={'particle':'#all'},elements=[cube('#all',1),cube('#overlay',0)]))

# ---- roots at the foot of a trunk (block/RootBlock). The trunk is to the north. Sloping beams whose ends lie inside the
# trunk and the ground, so only the sides show; thinner towards the tip.
def beam(x0,x1,h,thick,angle,z0,z1):
    s=dict(uv=[x0,0,x1,16],texture='#bark'); side=dict(uv=[8-thick/2,0,8+thick/2,16],texture='#bark',rotation=90)
    return {'from':[x0,h-thick/2,z0],'to':[x1,h+thick/2,z1],'rotation':{'origin':[8,h,0],'axis':'x','angle':angle,'rescale':False},
            'faces':{'up':s,'down':s,'east':side,'west':side}}
ROOTS={'steep':[beam(5.5,10.5,8,5,45,-2,14),beam(6.5,9.5,3.5,3,22.5,0,14)],
       'low':[beam(5,11,5,4,22.5,-1,16)],
       'forked':[beam(3.5,8,7,4.5,45,-2,13),beam(9,12.5,4,3,22.5,-1,14)]}
for n,e in ROOTS.items(): w(A,'models/block/template_root_%s.json'%n,dict(parent='minecraft:block/block',textures={'particle':'#bark'},elements=e))
for wood in('alder','willow'):
    for n in ROOTS: w(A,'models/block/%s_root_%s.json'%(wood,n),dict(parent='%s:block/template_root_%s'%(NS,n),textures=dict(bark='%s:block/%s_log'%(NS,wood))))
    w(A,'blockstates/%s_root.json'%wood,{'variants':{'facing='+d:[dict(model='%s:block/%s_root_%s'%(NS,wood,n),**({'y':y} if y else {})) for n in ROOTS] for d,y in(('north',0),('east',90),('south',180),('west',270))}})

AX=[('north','south'),('east','west'),('up','down')]
def straight(ax): return {d:('true' if d in ax else 'false') for d in DIRS}
def not_straight(ax): return {'OR':[{d:('false' if d in ax else 'true')} for d in DIRS]}
def branch_state(pre,extra=[]):
    parts=list(extra)
    for ax,r in((AX[0],{}),(AX[1],{'y':90}),(AX[2],{'x':90})): parts.append(dict(when=straight(ax),apply=dict(model=pre+'_straight',**r)))
    for d in DIRS:
        for v,m in(('true','_arm'),('false','_cap')):
            parts.append(dict(when={'AND':[{d:v}]+[not_straight(x) for x in AX]},apply=dict(model=pre+m,**ROT[d])))
    return {'multipart':parts}

# ---- twig art: bark-coloured stem + clusters cut from that wood's own leaf texture
SK={'broad':([[(8,15),(8,14),(7,13),(7,12),(7,11),(8,10),(8,9),(8,8),(9,7),(9,6)],[(7,12),(6,11),(5,10),(4,9)],[(8,10),(9,10),(10,9),(11,9),(12,8)],[(8,8),(7,7),(6,6),(6,5)]],[(3,8.5,3.2),(12,7.5,3.4),(6,4,3.2),(10.5,3,3.1),(8,8,2.4),(5,12,1.9),(10.5,11.5,2.0)]),
 'conifer':([[(8,15),(8,14),(8,13),(8,12),(8,11),(8,10),(8,9),(8,8),(8,7),(8,6),(8,5)],[(8,12),(7,11),(6,11),(5,10)],[(8,11),(9,10),(10,10),(11,9)],[(8,8),(7,7),(6,7)],[(8,7),(9,6),(10,6)]],[(4,11,2.7),(12,10.5,2.8),(8,2.5,2.0),(5.5,7,2.4),(10.5,6,2.5),(8,9.5,2.3)]),
 'droop':([[(8,15),(8,14),(7,13),(7,12),(7,11),(6,10),(6,9),(6,8),(6,7),(6,6),(5,5),(5,4)],[(7,12),(8,11),(9,10),(9,9),(10,8),(10,7),(10,6)],[(7,13),(5,12),(4,11),(3,10),(3,9)]],[(5,2.5,2.1),(5.5,6,2.1),(10,4.5,2.2),(10,8,2.1),(3,8.5,2.1),(3,11.5,1.5),(7,10,1.7),(12,6,1.3)])}
def lum(c): return .299*c[0]+.587*c[1]+.114*c[2]
def twig(wood,log,leaf):
    st=STYLE.get(wood,'broad'); lines,cl=SK[st]; r=random.Random(wood)
    pal=sorted({p[:3] for p in log.get_flattened_data()},key=lum); dk,md=pal[len(pal)*2//5],pal[len(pal)*3//4]
    flip=r.random()<.5; X=lambda x:(15-x if flip else x)
    T=Image.new('RGBA',(16,16)); F=Image.new('RGBA',(16,16))
    for i,l in enumerate(lines):
        for j,(x,y) in enumerate(l):
            T.putpixel((X(x),y),md+(255,))
            if i==0 and j<5: T.putpixel((X(min(15,x+1)),y),dk+(255,))
    ox,oy=r.randrange(16),r.randrange(16)
    for cx,cy,rad in cl:
        for x in range(16):
            for y in range(16):
                d=((X(x)-cx)**2+(y-cy)**2)**.5
                if d<rad+r.random()*.7-.35:
                    p=leaf.getpixel(((x+ox)%16,(y+oy)%16))
                    if p[3]>127: F.putpixel((x,y),p[:3]+(255,)); T.putpixel((x,y),(0,0,0,0))   # masks never overlap: no z-fighting
    return T,F
def load(p): return Image.open(p).convert('RGBA').crop((0,0,16,16))
tx=os.path.join(A,'textures/block'); lang={'block.%s.%s_root'%(NS,x):x.title()+' Root' for x in('alder','willow')}; branches=[]; leafy=[]; twigs=[]
for wood in MOD+VAN:
    van=wood in VAN; src=VT if van else tx; ns='minecraft' if van else NS; bark='%s:block/%s_log'%(ns,wood); leaves='%s:block/%s_leaves'%(ns,wood)
    T,F=twig(wood,load(os.path.join(src,wood+'_log.png')),load(os.path.join(src,wood+'_leaves.png'))); tint=TINT.get(wood)
    split=tint is not None or not van   # foliage on its own tinted layer: vanilla greyscale leaves, and all of ours
    if split: F.save(os.path.join(tx,wood+'_twigs_foliage.png'))
    else: T.alpha_composite(F)
    if not van and os.path.exists(os.path.join(tx,wood+'_leaves_overlay.png')):
        w(A,'models/block/%s_leaves.json'%wood,dict(parent='%s:block/template_leaves_overlay'%NS,textures=dict(all=leaves,overlay=leaves+'_overlay')))
    T.save(os.path.join(tx,wood+'_twigs.png'))
    faces=[leaves]   # more faces from draw_leaves.py, picked at random per block
    for face in 'bc' if not van else '':
        q=leaves+'_'+face; faces.append(q)
        over=os.path.exists(os.path.join(tx,wood+'_leaves_overlay_'+face+'.png'))
        w(A,'models/block/%s_leaves_%s.json'%(wood,face),dict(parent='%s:block/template_leaves_overlay'%NS,textures=dict(all=q,overlay=leaves+'_overlay_'+face)) if over else dict(parent='minecraft:block/leaves',textures=dict(all=q)))
    if not van: w(A,'blockstates/%s_leaves.json'%wood,{'variants':{'':[dict(model=q) for q in faces]}})
    for n in('branch','thin_branch'):
        for m in('straight','arm','cap'): w(A,'models/block/%s_%s_%s.json'%(wood,n,m),dict(parent='%s:block/template_%s_%s'%(NS,n,m),textures=dict(bark=bark)))
    p='%s:block/%s'%(NS,wood)
    w(A,'blockstates/%s_branch.json'%wood,branch_state(p+'_branch'))
    w(A,'blockstates/%s_leafy_branch.json'%wood,branch_state(p+'_thin_branch',[dict(apply=[dict(model=q) for q in faces] if len(faces)>1 else dict(model=leaves))]))
    t=dict(twig=p+'_twigs',**({'foliage':p+'_twigs_foliage'} if split else {}))
    w(A,'models/block/%s_twigs.json'%wood,dict(parent='%s:block/template_twigs%s'%(NS,'_tinted' if split else ''),textures=t))
    R=dict(up={},down={'x':180},north={'x':90},south={'x':90,'y':180},west={'x':90,'y':270},east={'x':90,'y':90})
    w(A,'blockstates/%s_twigs.json'%wood,{'variants':{'facing='+d:dict(model=p+'_twigs',**r) for d,r in R.items()}})
    w(A,'models/item/%s_twigs.json'%wood,dict(parent='minecraft:item/generated',textures=dict(layer0=t['twig'],**({'layer1':t['foliage']} if split else {}))))
    im=lambda m,ts=None:{'model':dict(type='minecraft:model',model=m,**({'tints':ts} if ts else {}))}
    k=lambda v:{'type':'minecraft:constant','value':v}
    w(A,'items/%s_branch.json'%wood,im(p+'_branch_straight')); w(A,'items/%s_leafy_branch.json'%wood,im(leaves,[k(tint)] if tint else None))
    w(A,'items/%s_twigs.json'%wood,im('%s:item/%s_twigs'%(NS,wood),[k(-1),k(tint)] if tint else None))
    N=wood.replace('_',' ').title()
    for b,l in(('branch','Branch'),('leafy_branch','Leafy Branch'),('twigs','Twigs')): lang['block.%s.%s_%s'%(NS,wood,b)]=N+' '+l
    branches.append('%s:%s_branch'%(NS,wood)); leafy.append('%s:%s_leafy_branch'%(NS,wood)); twigs.append('%s:%s_twigs'%(NS,wood))
    self=lambda i:{'rolls':1,'entries':[{'type':'minecraft:item','name':i}],'conditions':[{'condition':'minecraft:survives_explosion'}]}
    for b in('branch','leafy_branch'): w(D,'%s/loot_table/blocks/%s_%s.json'%(NS,wood,b),{'type':'minecraft:block','pools':[self('%s:%s_branch'%(NS,wood))]})
    vine=json.load(open(os.path.join(a.vanilla,'data/minecraft/loot_table/blocks/vine.json')))
    vine=json.loads(json.dumps(vine).replace('minecraft:blocks/vine','%s:blocks/%s_twigs'%(NS,wood)).replace('"minecraft:vine"','"%s:%s_twigs"'%(NS,wood)))
    w(D,'%s/loot_table/blocks/%s_twigs.json'%(NS,wood),vine)
tag=lambda ns,n,v:w(D,'%s/tags/block/%s.json'%(ns,n),{'values':v})
tag(NS,'branches',branches+leafy)
tag(NS,'leafy_branches',leafy); tag('minecraft','prevents_nearby_leaf_decay',['#%s:branches'%NS]); tag('minecraft','mineable/axe',branches); tag('minecraft','mineable/hoe',leafy+twigs)
lp=os.path.join(A,'lang/en_us.json'); L=json.load(open(lp)); L.update(lang); json.dump(L,open(lp,'w'),indent=2)
print(len(lang),'blocks')
