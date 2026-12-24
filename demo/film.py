import sys, subprocess, os
from kit import *
B=72                                  # one bar at 100 beats a minute
T=dict(problem=0,title=3*B,order=4*B,rule=8*B,history=13*B,look=15*B,private=19*B,end=21*B,stop=23*B)
O,R_,HI,L_,PR,E=(T[k] for k in ('order','rule','history','look','private','end'))
CL={}
def clip(n):
    if n not in CL: CL[n]=Clip(n)
    return CL[n]

# ---------------------------------------------------------------- the phone's screen over time
# (from, to, clip, first frame, last frame) in video frames
CUT=[(O,O+22,'order',8,30),(O+22,O+94,'order',30,102),(O+94,O+160,'order',129,195),(O+160,O+170,'order',204,214),
     (O+170,O+232,'order',230,292),(O+232,O+262,'order',300,330),(O+262,R_,'order',331,344),
     (R_,R_+115,'rule',0,115),(R_+115,R_+340,'rule',115,398),(R_+340,HI,'rule',398,404),
     (HI,HI+128,'history',0,127),(HI+128,L_,'history',127,127),
     (L_,L_+14,'look',4,18),(L_+14,L_+43,'look',20,49),(L_+43,L_+72,'look',49,101),(L_+72,L_+141,'look',101,170),(L_+141,L_+181,'look',170,245),(L_+181,L_+192,'look',245,245),
     (L_+192,L_+212,'dark',14,50),(L_+212,L_+217,'dark',50,55),(L_+217,L_+243,'dark',55,89),(L_+243,PR,'dark',89,143),(PR,PR+40,'dark',143,143)]
TAB=dict(Devices=(142,2140),Rules=(390,2140),History=(638,2140),Settings=(886,2140))
TAPS=[(R_-9,'Rules'),(HI-9,'History'),(L_-9,'Devices'),(L_+192-9,'Settings')]   # taps between clips: pressed for 5 frames, then the new page fades in
def screen(f):
    for a,b,n,p,q in CUT:
        if a<=f<b: return clip(n),p+(q-p)*(f-a)/max(1,b-a)
    a,b,n,p,q=CUT[-1]; return clip(n),q
def ui(f):
    """image, image to fade to, how far, finger"""
    c,i=screen(f); img=c.image(i); img2=None; x=0; fin=None
    for a,t in TAPS:
        if a+5<=f<a+9: 
            d,j=screen(a+9); img2=d.image(j); x=(f-a-4)/5
    # touches: the finger lands a little before it presses, and leaves a ring
    for g in range(-5,9):
        d,j=screen(f-g) if g>=0 else screen(f-g)
        if d is not c: continue
        t=d.touch.get(int(round(j)))
        if t is None: continue
        if g==0: return img,img2,x,(*t,1,0)
        if g<0 and (fin is None): fin=(*t,1+g/6,0)
        if g>0 and (fin is None or fin[3]==0 and fin[2]<.5): fin=(*t,max(0,1-g/3),g/9); break
    for a,t in TAPS:
        p=TAB[t]
        if a<=f<a+5: return img,img2,x,(*p,1,0)
        if a-6<=f<a: return img,img2,x,(*p,(f-a+6)/6,0)
        if a+5<=f<a+14: return img,img2,x,(*p,max(0,1-(f-a-5)/3),(f-a-4)/9)
    return img,img2,x,fin

# ---------------------------------------------------------------- the camera: x, y and width of the screen
ALL=(0,60,443)   # whole phone in the frame
CAM=[(O-20,(1190,1120,700)),(O+13,(1120,84,700)),(O+94,(1120,84,700)),(O+236,(1120,84,700)),(O+258,(1330,60,443)),
     (R_+2,(1330,60,443)),(R_+22,(180,72,600)),(R_+36,(180,72,600)),(R_+58,(170,40,660)),(R_+108,(170,40,660)),(R_+126,(250,-230,800)),(R_+172,(250,-230,800)),
     (R_+192,(300,60,443)),(R_+236,(300,60,443)),(R_+252,(170,70,690)),(R_+286,(170,70,690)),(R_+300,(300,60,443)),(HI,(300,60,443)),
     (HI+22,(1120,84,700)),(HI+112,(1120,84,700)),(HI+128,(1330,60,443)),(L_+2,(1330,60,443)),(L_+16,(1120,84,700)),(L_+38,(1120,84,700)),
     (L_+68,(1100,-690,720)),(L_+136,(1100,-690,720)),(L_+158,(1120,84,700)),(L_+172,(1330,60,443)),(L_+214,(1330,60,443)),(L_+244,(1330,60,443)),(L_+262,(1120,84,700)),(PR-8,(1120,84,700)),(PR+12,(1190,1240,700))]
def cam(f):
    x,y,w=keys(f,CAM); return x,y+4*math.sin(f/33),w     # never quite still
def at(f,ux,uy):
    x,y,w=cam(f); return x+ux*w/UW,y+uy*w/UW

# ---------------------------------------------------------------- scenes
def problem(c,f):
    c.clear(rgb(NAVY)); g=f
    px,py=360,650; hx,hy=1330,470; wx,wy=1330,830; R=74
    a=both(part(g,10,30)); red=swoop(px+60,py-26,hx-R+6,hy,110); tea=swoop(px+60,py+26,wx-R+6,wy,110)
    ring=[k for k in (54,72+36,72+72+18)]
    # the wire that carries the call grows thick
    thick=0
    for s,e in ((84,118),(162,216)): thick=max(thick,min(expo(part(g,s,8)),1-both(part(g,e,10))))
    if a>0:
        c.drawPath(trimmed(red,a),stroke(DRED,9)); c.drawPath(trimmed(tea,a),stroke(DTEAL,mix(9,24,thick)))
    # the phone rings
    shake=0
    for r in (54,132):
        if r<=g<r+26: shake=math.sin((g-r)*2.3)*7*(1-(g-r)/26)
        for d in (0,8):
            q=part(g,r+d,24)
            if 0<q<1: c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(px-60-70*out(q),py-68-70*out(q),120+140*out(q),136+140*out(q)),30+60*q,30+60*q),stroke('FFFFFF',5,(1-q)*.7))
    s=spring(g/FPS); c.save(); c.translate(px,py); c.rotate(shake); c.scale(s,s)
    c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(-60,-68,120,136),30,30),fill('EDF0FF')); icon(c,'phone',0,0,66,NAVY); c.restore()
    for (x,y,n,col,name,st) in ((hx,hy,'earphones',DRED,'Headset',34),(wx,wy,'watch',DTEAL,'Watch',38)):
        bump=1+.16*math.sin(math.pi*part(g,84,12))*(n=='watch')+.16*math.sin(math.pi*part(g,162,12))*(n=='watch')
        node(c,n,x,y,R,col,NAVY,spring((g-st)/FPS)*bump)
        q=expo(part(g,st+4,16))
        if q>0:
            text(c,name,x+R+34,y+2,62,'EDF0FF',700,a=q)
            if n=='earphones': sub='in your ears'
            else: sub='has your call' if (84<=g<122 or g>=162) else 'on your wrist'
            text(c,sub,x+R+36,y+48,38,DTEAL if sub.startswith('has') else DMUTE,600 if sub.startswith('has') else 400,0,a=q)
    # the call itself
    for s,e in ((62,84),(140,162)):
        if s<=g<=e+30:
            q=both(part(g,s,e-s)); x,y=along(tea,q); k=min(1,part(g,s-4,6))*(1-inn(part(g,e+4,8)))
            if k>0: c.drawCircle(x,y,40*k,fill('FFFFFF')); icon(c,'call',x,y,46*k,NAVY)
    rise(c,['You’re wearing both.'],120,220,112,'EDF0FF',g,16,end=50)
    rise(c,['A call goes to your watch.'],120,220,112,'EDF0FF',g,64,end=126)
    rise(c,['And the next one, too.'],120,220,112,'EDF0FF',g,134,end=None)
    q=expo(part(g,172,18)); text(c,'Android picks whichever connected last.',122,300,46,DMUTE,400,0,a=q)

def flood(c,f,start,length,path,colour,under):
    """The call's own wire shoots across, swells and becomes the next stage."""
    x=part(f,start,length)
    if x<=0: return
    c.save(); draw=out(part(f,start,length*.55),2); w=mix(26,2600,inn(part(f,start+length*.3,length*.7),4))
    c.drawPath(trimmed(path,draw),stroke(colour,w)); c.restore()

def title(c,f):
    g=f-T['title']; c.clear(rgb(BLUE))
    icon_at=(W/2,360); s=spring((g-2)/FPS)*(1-inn(part(g,55,9)))
    c.save(); c.translate(*icon_at); c.scale(s,s); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(-110,-110,220,220),56,56),fill('FFFFFF')); c.restore()
    icon(c,'earphones',icon_at[0],icon_at[1]+4,132*s,BLUE,drawn=both(part(g,4,20)))
    rise(c,['Wearable Freedom'],W/2,680,168,'FFFFFF',g,6,align='c',end=54)
    rise(c,['Your devices. Your rules.'],W/2,780,62,'DCE2FF',g,13,weight=600,align='c',track=0,end=52)

def words(c,f):
    """The big words next to the phone."""
    x=120
    g=f-O
    if O-10<=f<R_:
        rise(c,['Put them','in order.'],x,430,176,INK,g,6,end=88)
        q=expo(part(g,16,16))*(1-part(g,84,8)); text(c,'Just drag.',x+6,730,56,MUTE,400,0,a=q)
        rise(c,['Calls go to','the first one.'],x,430,150,INK,g,96,end=164)
        q=expo(part(g,106,16))*(1-part(g,160,8)); text(c,'However you answer.',x+6,690,56,MUTE,400,0,a=q)
        rise(c,['When it leaves,','the next one','steps in.'],x,370,140,INK,g,172,end=268)
    g=f-HI
    if HI<=f<L_:
        rise(c,['See what ran.','And why.'],x,450,146,INK,g,14,end=124)
        q=expo(part(g,26,16))*(1-part(g,120,8)); text(c,'If something goes wrong, it says so.',x+6,720,50,MUTE,400,0,a=q)
    g=f-L_
    if L_<=f<PR+4:
        rise(c,['Make it','yours.'],x,430,190,INK,g,12,end=182)
        d=L_+218
        rise(c,['Light or','dark.'],x,430,190,INK,g,194,end=284)
        if f>=d-1:
            # Each letter changes colour exactly where the dark reaches it.
            tx,ty=at(d,*TOUCH_DARK); c.save(); c.clipPath(skia.Path.Circle(tx,ty,2300*both(part(f,d-1,18))),skia.ClipOp.kIntersect,True); c.clear(rgb('070B20')); rise(c,['Light or','dark.'],x,430,190,'EDF0FF',g,194,end=284); c.restore()

def ruleside(c,f):
    """When, only if, then: wires run from the parts on the screen to the words."""
    g=f-R_
    x0=980
    if g<44: rise(c,['Then give it','rules.'],x0+60,430,140,'FFFFFF',g,8,end=34)
    leave=None
    rows=[(48,563,'When','your headset connects',250,RED),(62,827,'Only if','it is night',520,INK),(76,1229,'Then','play music, quietly',790,'FFFFFF')]
    for st,uy,w,sub,ty,col in rows:
        q=both(part(g,st,18)); gone=both(part(g,112,16))
        if q<=0 or gone>=1: continue
        sx,sy=at(f,1000,uy); p=swoop(sx,sy,x0+60,ty-34,60)
        if gone>0: c.drawPath(trimmed(p,1,gone),stroke(col,14))
        else: c.drawPath(trimmed(p,q),stroke(col,14))
        rise(c,[w],x0+100,ty,132,'FFFFFF',g,st+8,end=108); a=expo(part(g,st+16,16))*(1-part(g,106,8)); text(c,sub,x0+104,ty+64,50,'DCE2FF',400,0,a=a)
    # Then the owner changes it
    x1=1170
    rise(c,['Tap a part','to change it.'],x1,470,116,'FFFFFF',g,128,end=182)
    rise(c,['Add as much','as you like.'],x1-100,470,126,'FFFFFF',g,196,end=240)
    rise(c,['Name it.'],x1-120,470,150,'FFFFFF',g,250,end=286)
    rise(c,['Make it once.','It runs by itself.'],x1-240,470,126,'FFFFFF',g,304,end=350)

def stage(c,f):
    """What the phone stands on."""
    if f<R_-2: c.clear(rgb('D5DCEE')); return
    c.clear(rgb('D5DCEE'))
    # blue pours in from the right for the rules and drains away afterwards
    a=both(part(f,R_-2,22)); b=both(part(f,HI-2,22))
    if a>0 and b<1: c.drawRect(skia.Rect.MakeLTRB(W*(1-a) if a<1 else 0, 0, W*(1-b), H),fill(BLUE))
    d=L_+218
    if f>=d-1:
        x,y=at(d,*TOUCH_DARK); q=both(part(f,d-1,18)); c.drawCircle(x,y,2300*q,fill('070B20'))

TOUCH_DARK=(705,632)
def onphone(c,f):
    stage(c,f)
    if R_-2<=f<HI+4: ruleside(c,f)
    words(c,f)
    img,i2,x,fin=ui(f); px,py,w=cam(f); dark=f>=L_+217
    phone(c,px,py,w,img,i2,x,dark,fin)

def private(c,f):
    g=f-PR; c.clear(rgb('070B20'))
    px,py=300,560
    items=[('Internet',200),('Contacts',430),('Messages',660),('Location',890)]; x1=1240
    for i,(n,y) in enumerate(items):
        st=8+i*4; q=both(part(g,st,20)); p=swoop(px+64,py+(i-1.5)*24,x1-8,y-20,70,mx=700+34*(i in (1,2))); cut=36+i*18; snap=part(g,cut,7)
        L=1 if g<cut else mix(1,.80,out(snap)); wob=1
        col=mixc('8E9DFF',DRED,1 if g>=cut else 0)
        if q>0: c.drawPath(trimmed(p,q*L),stroke(col,11))
        if g>=cut:
            ex,ey=along(p,.80); hgt=26*back(snap); c.drawLine(ex,ey-hgt,ex,ey+hgt,stroke(DRED,11))
            for k in range(5):
                z=part(g,cut,14)
                if 0<z<1: an=-1+.5*k; c.drawCircle(ex+30+150*out(z)*math.cos(an),ey+150*out(z)*math.sin(an),7*(1-z),fill(DRED))
        a=expo(part(g,st+14,14)); tx=x1+20; col=mixc('EDF0FF','6B76A8',expo(part(g,cut,10)))
        if a>0: text(c,n,tx+(1-a)*40,y,112,skia.Color4f(col.fR,col.fG,col.fB,a),700)
    s=spring(g/FPS)
    c.save(); c.translate(px,py); c.scale(s,s); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(-64,-74,128,148),32,32),fill('EDF0FF')); icon(c,'phone',0,0,70,NAVY); c.restore()
    rise(c,['None of its','business.'],120,190,118,'EDF0FF',g,4)
    q=expo(part(g,98,18)); text(c,'The app cannot reach any of these.',122,962,44,DMUTE,400,0,a=q); text(c,'No account. No ads.',122,1020,44,DMUTE,400,0,a=q)

def end(c,f):
    g=f-E; c.clear(rgb(BLUE))
    # the three wires come home
    cx,cy=W/2,300
    s=spring((g-4)/FPS)
    for i,(col,side) in enumerate(((RED,-1),(DTEAL,1))):
        p=skia.Path(); x=cx+side*110; p.moveTo(cx if False else (-40 if side<0 else W+40),cy+side*26); p.lineTo(x,cy+side*26); q=out(part(g,0,20)); c.drawPath(trimmed(p,q),stroke(col,26))
    # calls keep coming in along the wires, and land on the beat
    bump=0
    for k in range(2,7):
        land=k*18; side=-1 if k%2==0 else 1; q=part(g,land-22,22)
        if 0<q<1: x=mix(-40 if side<0 else W+40,cx+side*110,inn(q,2)*.35+q*.65); c.drawCircle(x,cy+side*26,34,fill('FFFFFF')); icon(c,'call',x,cy+side*26,40,NAVY)
        bump=max(bump,math.sin(math.pi*part(g,land,10)))
    s*=1+.06*bump
    c.save(); c.translate(cx,cy); c.scale(s,s); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(-116,-116,232,232),58,58),fill('FFFFFF')); c.restore()
    icon(c,'earphones',cx,cy+4,140*s,BLUE)
    rise(c,['Wearable Freedom'],cx,600,150,'FFFFFF',g,8,align='c')
    rise(c,['Free and open source, for Android 12 and newer.'],cx,690,54,'DCE2FF',g,18,weight=400,align='c',track=0)
    q=expo(part(g,30,18)); w=width('github.com/MehulKumars/Wearable-Freedom',54,600,0)
    c.save(); c.translate(0,(1-q)*30); c.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(cx-w/2-52,768,w+104,104),52,52),fill('FFFFFF',q)); text(c,'github.com/MehulKumars/Wearable-Freedom',cx,838,54,BLUE,600,0,a=q,align='c'); c.restore()
    q=expo(part(g,44,18)); text(c,'Early test build. These are the app’s real screens, with made-up devices.',cx,980,36,'C3CCFF',400,0,a=q,align='c')
    z=part(f,T['stop']-14,14)
    if z>0: c.drawRect(skia.Rect.MakeWH(W,H),fill('000000',z*z))

def frame(c,f):
    if f<T['title']: problem(c,f)
    elif f<O-8: title(c,f)
    elif f<PR+8: onphone(c,f)
    elif f<E: private(c,f)
    else: end(c,f)
    # wires that carry one scene into the next
    a=skia.Path(); a.moveTo(1330,830); a.lineTo(1330,700); a.quadTo(1330,540,1170,540); a.lineTo(-200,540)
    if T['title']-13<=f<T['title']: flood(c,f,T['title']-13,13,a,BLUE,None)
    if O-8<=f<O+10:
        # the blue sinks away
        q=both(part(f,O-8,17)); c.drawRect(skia.Rect.MakeLTRB(0,H*q,W,H),fill(BLUE))
    b=skia.Path(); b.moveTo(364,560); b.lineTo(900,560); b.lineTo(2100,560)
    if E-12<=f<E: flood(c,f,E-12,12,b,BLUE,None)

def surface(): return skia.Surface.MakeRaster(skia.ImageInfo.Make(W,H,skia.kBGRA_8888_ColorType,skia.kPremul_AlphaType))
def still(f,path):
    s=surface(); frame(s.getCanvas(),f); s.makeImageSnapshot().save(path,skia.kPNG)
def render(a,b,path):
    tmp=path.replace('.mp4','.part.mp4')
    p=subprocess.Popen(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','bgra','-s',f'{W}x{H}','-r',str(FPS),'-i','-','-vf','scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd,format=yuv420p','-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709','-c:v','libx264','-preset','slow','-crf','17','-g','60',tmp],stdin=subprocess.PIPE)
    s=surface(); arr=np.empty((H,W,4),np.uint8)
    for f in range(a,b):
        frame(s.getCanvas(),f); s.readPixels(s.imageInfo(),arr,W*4,0,0); p.stdin.write(arr.tobytes())
    p.stdin.close(); assert p.wait()==0; os.replace(tmp,path)
if __name__=='__main__':
    if sys.argv[1]=='still':
        for f in sys.argv[2:]: still(int(f),S+f'out/s{int(f):04d}.png')
    else: render(int(sys.argv[2]),int(sys.argv[3]),sys.argv[4])
