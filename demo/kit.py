import math, os, re, functools, numpy as np, skia, uharfbuzz as hb
S=os.path.dirname(os.path.abspath(__file__))+'/'
ICONS=S+'../app/src/main/res/drawable/ic_%s.xml'
W,H,FPS=1920,1080,30
def rgb(h,a=1.0): h=h.lstrip('#'); return skia.Color4f(int(h[0:2],16)/255,int(h[2:4],16)/255,int(h[4:6],16)/255,a)
NAVY,INK,BOARD,SHEET,BLUE='0F1533','1A2145','E9EDF5','FBFCFF','2B46F0'
RED,TEAL,AMBER,VIOLET='E8453C','00917C','C97A00','7A4FE0'
DRED,DTEAL,DAMBER,DVIOLET='FF7A70','3FD1B8','FFB84D','B79BFF'
MUTE,DMUTE,LINE,DLINE='555E80','A9B2D4','CDD4E6','3A4577'
# ---- time
def clamp(x,a=0.0,b=1.0): return max(a,min(b,x))
def part(f,start,length): return clamp((f-start)/length)
def out(x,p=3): return 1-(1-clamp(x))**p
def inn(x,p=3): return clamp(x)**p
def both(x,p=3): x=clamp(x); return 4*x**3 if x<.5 and p==3 else (1-(-2*x+2)**3/2 if p==3 else x*x*(3-2*x))
def expo(x): x=clamp(x); return 1 if x>=1 else 1-2**(-10*x)
def back(x,s=1.5): x=clamp(x)-1; return 1+(s+1)*x**3+s*x**2
def spring(t,freq=2.6,damp=6.5):
    """t in seconds; settles at 1 with a small overshoot"""
    return 0 if t<=0 else 1-math.exp(-damp*t)*math.cos(2*math.pi*freq*t*.6)
def mix(a,b,x): return a+(b-a)*x
def mixc(a,b,x):
    a=a if isinstance(a,skia.Color4f) else rgb(a); b=b if isinstance(b,skia.Color4f) else rgb(b)
    return skia.Color4f(mix(a.fR,b.fR,x),mix(a.fG,b.fG,x),mix(a.fB,b.fB,x),mix(a.fA,b.fA,x))
def keys(f,ks,ease=both):
    """ks: [(frame, value or tuple)]; eased between neighbours"""
    if f<=ks[0][0]: return ks[0][1]
    for (a,va),(b,vb) in zip(ks,ks[1:]):
        if f<=b:
            x=ease((f-a)/(b-a)); return tuple(mix(p,q,x) for p,q in zip(va,vb)) if isinstance(va,tuple) else mix(va,vb,x)
    return ks[-1][1]
# ---- paint
def fill(c,a=1.0):
    c=c if isinstance(c,skia.Color4f) else rgb(c); p=skia.Paint(AntiAlias=True); p.setColor4f(skia.Color4f(c.fR,c.fG,c.fB,c.fA*a)); return p
def stroke(c,w,a=1.0,dash=None):
    p=fill(c,a); p.setStyle(skia.Paint.kStroke_Style); p.setStrokeWidth(w); p.setStrokeCap(skia.Paint.kRound_Cap); p.setStrokeJoin(skia.Paint.kRound_Join)
    if dash: p.setPathEffect(skia.DashPathEffect.Make(list(dash),0))
    return p
# ---- type: HarfBuzz for kerning, tracking on top
class Face:
    def __init__(s,w):
        f=S+f'fonts/a{w}.ttf'; s.tf=skia.Typeface.MakeFromFile(f); face=hb.Face(hb.Blob.from_file_path(f)); s.hb=hb.Font(face); s.upem=face.upem
FACES={w:Face(w) for w in (400,600,700)}
@functools.lru_cache(4096)
def shaped(text,size,weight,track):
    fc=FACES[weight]; b=hb.Buffer(); b.add_str(text); b.guess_segment_properties(); hb.shape(fc.hb,b,{'kern':True,'liga':True})
    k=size/fc.upem; x=0; gs=[]; xs=[]
    for i,p in zip(b.glyph_infos,b.glyph_positions): gs.append(i.codepoint); xs.append(x+p.x_offset*k); x+=p.x_advance*k+track*size
    font=skia.Font(fc.tf,size); font.setEdging(skia.Font.Edging.kAntiAlias); font.setSubpixel(True); font.setHinting(skia.FontHinting.kNone)
    bl=skia.TextBlobBuilder(); bl.allocRunPosH(font,gs,xs,0); return bl.make(),x-track*size
def width(t,size,weight=700,track=-.015): return shaped(t,size,weight,track)[1]
def text(c,t,x,y,size,colour,weight=700,track=-.015,a=1.0,align='l'):
    if not t: return
    b,w=shaped(t,size,weight,track); x-= w if align=='r' else w/2 if align=='c' else 0
    c.drawTextBlob(b,x,y,fill(colour,a))
def rise(c,lines,x,y,size,colour,f,start,weight=700,lead=1.04,end=None,align='l',stag=3,dur=16,track=-.015):
    """Lines come up from behind their own baseline, and leave upwards."""
    for i,l in enumerate(lines):
        yy=y+i*size*lead; p=expo(part(f,start+i*stag,dur)); q=0 if end is None else inn(part(f,end+i*2,9))
        if p<=0 or q>=1: continue
        c.save(); c.clipRect(skia.Rect.MakeLTRB(-50,yy-size*.90,W+50,yy+size*.30)); text(c,l,x,yy+(1-p)*size*1.2-q*size*1.25,size,colour,weight,track,align=align); c.restore()
# ---- icons from the app itself
def svg(d):
    path=skia.Path(); t=re.findall(r'[A-Za-z]|-?\d*\.?\d+',d); i=0; cmd=None; x=y=0
    def n():
        nonlocal i; i+=1; return float(t[i-1])
    while i<len(t):
        if t[i].isalpha(): cmd=t[i]; i+=1
        if cmd=='M': x,y=n(),n(); path.moveTo(x,y); cmd='L'
        elif cmd=='L': x,y=n(),n(); path.lineTo(x,y)
        elif cmd=='H': x=n(); path.lineTo(x,y)
        elif cmd=='V': y=n(); path.lineTo(x,y)
        elif cmd in 'Aa':
            rx,ry,r,l,s=n(),n(),n(),n(),n(); X,Y=n(),n()
            if cmd=='a': X+=x; Y+=y
            path.arcTo(rx,ry,r,skia.Path.kLarge_ArcSize if l else skia.Path.kSmall_ArcSize,skia.PathDirection.kCW if s else skia.PathDirection.kCCW,X,Y); x,y=X,Y
        elif cmd=='C': a=[n() for _ in range(6)]; path.cubicTo(*a); x,y=a[4],a[5]
        elif cmd in 'Zz': path.close()
        else: raise ValueError(cmd)
    return path
@functools.lru_cache(None)
def icon_paths(name): return [svg(d) for d in re.findall(r'pathData="([^"]+)"',open(ICONS%name).read())]
def icon(c,name,cx,cy,size,colour,a=1.0,drawn=1.0,w=2.0):
    c.save(); c.translate(cx-size/2,cy-size/2); c.scale(size/24,size/24); p=stroke(colour,w,a)
    if drawn<1: p.setPathEffect(skia.TrimPathEffect.Make(0,max(drawn,.0001)))
    if drawn>0:
        for q in icon_paths(name): c.drawPath(q,p)
    c.restore()
def node(c,name,x,y,r,colour,glyph='FBFCFF',s=1.0,hollow=None,a=1.0):
    if s<=0: return
    r*=s
    if hollow: c.drawCircle(x,y,r,fill(hollow[0],a)); c.drawCircle(x,y,r-r*.05,stroke(hollow[1],r*.1,a)); glyph=hollow[2]
    else: c.drawCircle(x,y,r,fill(colour,a))
    icon(c,name,x,y,r*1.16,glyph,a)
def trimmed(path,to,frm=0.0):
    m=skia.PathMeasure(path,False); L=m.getLength(); out=skia.Path(); m.getSegment(L*frm,L*max(to,.0001),out,True); return out
def along(path,x):
    m=skia.PathMeasure(path,False); pos,tan=m.getPosTan(m.getLength()*clamp(x)); return pos.fX,pos.fY
def swoop(x0,y0,x1,y1,r=None,mx=None):
    """Out to the side, round a corner, up or down, round another corner: the app's own wires."""
    p=skia.Path(); p.moveTo(x0,y0); mx=mx or (x0+x1)/2; dy=y1-y0; r=min(r or 90,abs(dy)/2,abs(x1-x0)/2); s=1 if dy>0 else -1; d=1 if x1>x0 else -1
    if abs(dy)<2: p.lineTo(x1,y1); return p
    p.lineTo(mx-d*r,y0); p.quadTo(mx,y0,mx,y0+s*r); p.lineTo(mx,y1-s*r); p.quadTo(mx,y1,mx+d*r,y1); p.lineTo(x1,y1); return p
def shadow(c,rr,blur,dy,colour,a):
    p=fill(colour,a); p.setMaskFilter(skia.MaskFilter.MakeBlur(skia.kNormal_BlurStyle,blur)); c.save(); c.translate(0,dy); c.drawRRect(rr,p); c.restore()
# ---- the filmed screens
class Clip:
    def __init__(s,name):
        s.name=name; s.touch={}; s.n=0
        for l in open(S+f'film/{name}.txt'):
            q=l.split()
            if q[0]=='touch': s.touch[int(q[1])]=(int(q[2]),int(q[3]))
            if q[0]=='frames': s.n=int(q[1])
        s.data=np.memmap(S+f'film/{name}.raw',np.uint8,'r',shape=(s.n,2230,1030,4)); s.last=(None,None)
    def image(s,i):
        i=int(clamp(round(i),0,s.n-1))
        if s.last[0]!=i: s.last=(i,skia.Image.fromarray(np.array(s.data[i]),colorType=skia.kBGRA_8888_ColorType).withDefaultMipmaps())
        return s.last[1]
UW,UH=1030,2230
SAMPLE=skia.SamplingOptions(skia.FilterMode.kLinear,skia.MipmapMode.kLinear)
def phone(c,x,y,w,img,img2=None,x2=0.0,dark=False,finger=None,shade=.30,tilt=0.0):
    """x, y: top left of the screen itself. finger: (ux, uy, pressed 0..1, ripple 0..1)"""
    k=w/UW; h=UH*k; r=62*k*1.6; b=max(7,20*k)
    c.save()
    if tilt: c.rotate(tilt,x+w/2,y+h/2)
    body=skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(x-b,y-b,w+2*b,h+2*b),r+b,r+b)
    shadow(c,body,60*k*1.6,46*k*1.6,NAVY,shade)
    c.drawRRect(body,fill('10162F' if not dark else '05081A')); c.drawRRect(body,stroke('3B456F' if not dark else '46528A',max(1.5,2.4*k)))
    side=skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(x+w+b-1,y+h*.2,6*k*1.6,h*.075),3,3); c.drawRRect(side,fill('10162F'))
    c.save(); c.clipRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(x,y,w,h),r,r),skia.ClipOp.kIntersect,True)
    box=skia.Rect.MakeXYWH(x,y,w,h); c.drawImageRect(img,box,SAMPLE)
    if img2 is not None and x2>0: q=skia.Paint(AntiAlias=True); q.setAlphaf(x2); c.drawImageRect(img2,box,SAMPLE,q)
    ink='EDF0FF' if dark else INK
    text(c,'9:42',x+62*k,y+62*k,36*k,ink,600,0)
    bx,by=x+w-112*k,y+37*k; c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(bx,by,48*k,25*k),7*k,7*k),stroke(ink,3*k)); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(bx+5*k,by+5*k,29*k,15*k),3*k,3*k),fill(ink)); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(bx+51*k,by+8*k,4*k,9*k),2*k,2*k),fill(ink))
    c.drawCircle(x+w/2,y+48*k,15*k,fill('05081A'))
    if finger:
        ux,uy,p,q=finger; px,py=x+ux*k,y+uy*k; R=62*k
        if q>0: c.drawCircle(px,py,R*(1+1.1*out(q)),stroke(BLUE if not dark else '8E9DFF',5*k,(1-q)*.8))
        if p>0: c.drawCircle(px,py,R*mix(1.5,1,p),fill(INK if not dark else 'EDF0FF',.26*p)); c.drawCircle(px,py,R*mix(1.5,1,p),stroke('FFFFFF',5*k,.9*p))
    c.restore(); c.restore()
