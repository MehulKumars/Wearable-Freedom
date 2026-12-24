import os, sys, numpy as np, wave
from scipy.signal import butter, sosfilt, fftconvolve
import film as F
SR=48000; BEAT=.6; BAR=2.4; N=int(23*BAR*SR); rng=np.random.default_rng(7)
def buf(): return np.zeros((N+SR*4,2))
music,duck,fx,wet=buf(),buf(),buf(),buf()
def add(b,x,t,g=1.0,pan=0.0,send=0.0):
    i=int(t*SR); 
    if i<0 or i>=N: return
    if x.ndim==1: x=np.stack([x*np.cos((pan+1)*np.pi/4),x*np.sin((pan+1)*np.pi/4)],1)*1.2
    x=x[:len(b)-i]; b[i:i+len(x)]+=x*g
    if send: wet[i:i+len(x)]+=x*g*send
def t_(d): return np.arange(int(d*SR))/SR
def band(x,lo,hi): return sosfilt(butter(2,[lo,hi],'band',fs=SR,output='sos'),x)
def low(x,f): return sosfilt(butter(2,f,'low',fs=SR,output='sos'),x)
def high(x,f): return sosfilt(butter(2,f,'high',fs=SR,output='sos'),x)
def hz(m): return 440*2**((m-69)/12)
def pluck(m,d=.9,bright=1.0):
    t=t_(d); f=hz(m); x=np.sin(2*np.pi*f*t+.9*bright*np.sin(2*np.pi*f*4*t)*np.exp(-t*26))*np.exp(-t*5.2)+.25*np.sin(2*np.pi*f*2*t)*np.exp(-t*9)
    return x*np.minimum(1,t*700)
def bass(m,d):
    t=t_(d); f=hz(m); x=np.tanh(1.7*(np.sin(2*np.pi*f*t)+.35*np.sin(4*np.pi*f*t)*np.exp(-t*6))); return x*np.minimum(1,t*220)*np.minimum(1,(d-t)*40)
def pad(ms,d,cut=1500,att=.35):
    t=t_(d); L=np.zeros_like(t); R=np.zeros_like(t)
    for m in ms:
        for det,side in ((-.06,L),(.05,R),(.01,L),(-.015,R)):
            f=hz(m+det); ph=rng.random()*6.28
            for h in range(1,9): 
                if f*h<cut*3: side+=np.sin(2*np.pi*f*h*t+ph*h)/h**1.7
    e=np.minimum(1,t/att)*np.minimum(1,(d-t)/.5); return np.stack([high(low(L*e,cut),140),high(low(R*e,cut),140)],1)/len(ms)*1.25
def kick(): t=t_(.34); return np.sin(2*np.pi*(46*t+ (150-46)*(1-np.exp(-t*34))/34))*np.exp(-t*9.5)+.25*high(rng.standard_normal(len(t)),2500)*np.exp(-t*420)
def clap():
    t=t_(.26); n=band(rng.standard_normal(len(t)),900,5200); e=np.zeros_like(t)
    for o in (0,.011,.023): e+=np.where(t>=o,np.exp(-(t-o)*(95 if o<.02 else 20)),0)
    return n*e*.7
def hat(o=False): t=t_(.22 if o else .06); return high(rng.standard_normal(len(t)),8200)*np.exp(-t*(17 if o else 75))
def whoosh(d=.5,lo=300,hi=5200,peak=.6):
    t=t_(d); n=rng.standard_normal(len(t)); x=t/d; out=np.zeros_like(t); K=24
    for k in range(K):
        a=np.exp(-((x-(k+.5)/K)*K/1.6)**2); c=lo*(hi/lo)**((k+.5)/K); out+=band(n,c*.75,min(c*1.35,20000))*a
    return out*np.where(x<peak,(x/peak)**2,((1-x)/(1-peak))**1.6)
def tap(f=1500): t=t_(.07); return (np.sin(2*np.pi*(f*t-f*2.2*t*t))*np.exp(-t*75)+.35*band(rng.standard_normal(len(t)),1500,7000)*np.exp(-t*260))*np.minimum(1,t*2500)
def pop(m): t=t_(.22); f=hz(m); return np.sin(2*np.pi*(f*t+f*.02*(1-np.exp(-t*60))))*np.exp(-t*20)*np.minimum(1,t*900)
def thunk(): t=t_(.5); return np.sin(2*np.pi*(72*t+70*(1-np.exp(-t*30))/30))*np.exp(-t*8)
def snap(): t=t_(.16); return band(rng.standard_normal(len(t)),700,9000)*np.exp(-t*70)*.8+np.sin(2*np.pi*(900*t-2400*t*t))*np.exp(-t*50)*.7
def sec(f): return f/30
# ---- harmony: D A/C# Bm G
CH=[((50,57,62,66,69),38),((49,57,61,64,69),37),((47,54,59,62,66),35),((43,55,59,62,67),43)]
ARP=[(0,3),(3,4),(4,2),(6,3),(8,4),(10,1),(11,3),(14,2)]
def groove(b,ch,drums=1.0,arp=1.0,lift=0,fill=False):
    t0=b*BAR; notes,root=CH[ch]
    add(duck,pad([n for n in notes],BAR+.4,1300+lift*500),t0,.30,send=.25)
    for s,n in ARP: add(music,pluck(notes[n]+12,.8),t0+s*BEAT/4*1.0,.25*arp*(1 if s%4==0 else .8),pan=.45*np.sin(s*1.7+b),send=.35)
    for s,n in ARP: add(music,pluck(notes[(n+2)%5]+12,.7),t0+(s+16-8)*BEAT/4+BEAT*2-(8*BEAT/4),.18*arp,pan=-.45*np.sin(s*1.3+b),send=.35) if s<8 else None
    for beat,l in ((0,.5),(1.5,.4),(2.5,.35),(3.25,.3)): add(duck,bass(root,l),t0+beat*BEAT,.25)
    if drums:
        for q in (0,1,2,3): add(music,kick(),t0+q*BEAT,.42*drums)
        for q in (1,3): add(music,clap(),t0+q*BEAT,.38*drums,send=.2)
        for e in range(8): add(music,hat(e%2==1 and e in (3,7)),t0+(e+.0)*BEAT/2,(.17 if e%2 else .09)*drums,pan=.25)
        if fill:
            for k in range(6): add(music,clap(),t0+BEAT*(2.5+k/4),.10+.03*k)
# ---- the problem: uneasy, little more than a pulse
for b in range(3):
    add(duck,pad((47,54,62) if b<2 else (43,55,62),BAR+.3,900),b*BAR,.17,send=.3)
    for e in range(8): add(duck,bass(35 if b<2 else 31,.16),b*BAR+e*BEAT/2,.095 if e%2==0 else .05)
    for q in range(4): add(music,hat(),b*BAR+q*BEAT+BEAT/2,.03,pan=.3)
for r in (54,132):
    for k in range(6): add(fx,pluck((78,83)[k%2],.35,1.6),sec(r)+k*.085,.20,pan=-.3,send=.35)
for h in (84,162): add(fx,thunk(),sec(h),.62); add(fx,pop(59),sec(h),.18,send=.3)
add(fx,whoosh(.75,250,3800,.8),sec(62),.10,pan=.1); add(fx,whoosh(.75,250,3800,.8),sec(140),.10,pan=.1)
for f,m in ((34,71),(38,66)): add(fx,pop(m),sec(f),.20,pan=.35,send=.3)
add(fx,whoosh(1.1,200,8000,.93),sec(216)-1.02,.26)
# ---- title
add(music,kick(),3*BAR,.8); add(fx,thunk(),3*BAR,.5)
add(duck,pad((50,57,62,66,69,74),BAR+.6,2600,.02),3*BAR,.42,send=.5)
for k,m in enumerate((62,66,69,74,78,81,86)): add(music,pluck(m,1.1),3*BAR+k*BEAT/4,.20,pan=(-1)**k*.4,send=.5)
add(duck,bass(38,1.4),3*BAR,.36)
for k in range(4): add(music,clap(),3*BAR+BEAT*(3+k/4),.08+.04*k)
# ---- the app
for b in range(4,19): groove(b,(b-4)%4,drums=1.0 if b>=5 or True else .7,lift=1 if b>=8 else 0,fill=b in (7,12,18))
# ---- what it cannot reach: the drums stop, every cut is a beat
for b,c in ((19,2),(20,3)):
    add(duck,pad(CH[c][0],BAR+.4,1100),b*BAR,.34,send=.4)
for e in range(16): add(duck,bass(35 if e<8 else 31,.18),19*BAR+e*BEAT/2,.08)
for i in range(4): f=F.PR+36+i*18; add(fx,snap(),sec(f),.42,pan=.2,send=.35); add(fx,pop(66-i*2),sec(f),.16,pan=.3,send=.3)
add(fx,whoosh(1.3,200,9000,.94),sec(F.E)-1.22,.28)
# ---- home
for b in (21,): groove(b,0,lift=2)
add(music,kick(),21*BAR,.8); add(fx,thunk(),21*BAR,.45)
t0=22*BAR; add(music,kick(),t0,.75); add(duck,bass(38,2.2),t0,.36); add(duck,pad((50,57,62,66,69,74),2.6,2400,.02),t0,.42,send=.6)
for k,m in enumerate((62,66,69,74,78,81,86,90)): add(music,pluck(m,1.6),t0+k*BEAT/4,.19,pan=(-1)**k*.45,send=.7)
for k in range(2,7): add(fx,pop((74,69,78,74,81)[k-2]),sec(F.E+k*18),.16,pan=(-.3 if k%2==0 else .3),send=.4)
# ---- what the finger does
def finger(f):
    p=F.ui(f)[3]; return p is not None and p[2]>=1 and p[3]==0
prev=False
for f in range(F.O,F.PR):
    now=finger(f)
    if now and not prev: add(fx,tap(1350),sec(f),.30,pan=.15,send=.12)
    if prev and not now: add(fx,tap(1900),sec(f),.20,pan=.15,send=.12)
    prev=now
def when(clip,frame):
    for a,b,n,p,q in F.CUT:
        if n==clip and p<=frame<=q and q>p: return sec(a+(frame-p)*(b-a)/(q-p))
def mark(clip,word): return [int(l.split()[1]) for l in open(F.S+f'film/{clip}.txt') if l.startswith('mark') and l.split(None,2)[2].strip()==word]
add(fx,pop(62),when('order',mark('order','dropped')[0]),.34,pan=.3,send=.3); add(fx,pop(74),when('order',mark('order','dropped')[0])+.07,.24,pan=.3,send=.3)
c=when('order',129)
for k in range(4): add(fx,pluck((78,83)[k%2],.35,1.6),c+k*.085,.16,pan=.3,send=.35)
add(fx,pop(50),when('order',230),.3,pan=.3,send=.3); add(fx,pop(66),when('order',300),.26,pan=.3,send=.3)
for k in range(3): add(fx,pop((69,74,78)[k]),sec(F.R_+(48,62,76)[k]+8),.26,pan=.3,send=.4); add(fx,whoosh(.55,400,4200,.75),sec(F.R_+(48,62,76)[k])-.05,.07)
n0=mark('rule','name')[0]
for k in range(12): add(fx,tap(2300+130*(k%3)),when('rule',n0+12+2*k),.12,pan=-.2)
s0=mark('rule','slide')[0]
for k in range(5): add(fx,tap(2600-120*k),when('rule',s0+10+4*k),.10,pan=-.1)
add(fx,pop(74),when('rule',mark('rule','save')[0]+6),.28,send=.4); add(fx,pop(81),when('rule',mark('rule','save')[0]+6)+.08,.22,send=.4)
for w,m in (('connected',69),('rule',74)): add(fx,pop(m),when('history',mark('history',w)[0]),.28,pan=.3,send=.4)
for k,f in enumerate(mark('look','colour')): add(fx,pop((69,72,76)[k]),when('look',f+5),.26,pan=.3,send=.4)
d=sec(F.L_+217); add(fx,thunk(),d,.6); add(fx,whoosh(.8,120,2600,.3),d-.05,.26,send=.3)
for f in (F.O-8,F.R_-2,F.HI-2): add(fx,whoosh(.7,250,5200,.5),sec(f)-.05,.17)
# ---- mix: the kick makes room for itself, one room for everything
env=np.ones(len(duck))
kicks=[b*BAR+q*BEAT for b in range(4,19) for q in range(4)]+[b*BAR+q*BEAT for b in (21,) for q in range(4)]+[3*BAR,22*BAR]
k=t_(.30); shape=1-.62*np.exp(-k*11)*np.minimum(1,k*400)
for t in kicks: i=int(t*SR); env[i:i+len(shape)]=np.minimum(env[i:i+len(shape)],shape)
t=t_(1.9); ir=np.stack([low(high(rng.standard_normal(len(t)),260),6500)*np.exp(-t*3.6) for _ in (0,1)],1); ir/=np.sqrt((ir**2).sum(0))
room=np.stack([fftconvolve(wet[:,c],ir[:,c])[:len(wet)] for c in (0,1)],1)
mix=music*1.25+duck*env[:,None]*.62+fx*1.0+room*.55; mix=mix[:N]
mix=np.stack([high(mix[:,c],28) for c in (0,1)],1); mix/=np.abs(mix).max(); mix=np.tanh(mix*1.45)/np.tanh(1.45)
fade=int(.55*SR); mix[-fade:]*=np.linspace(1,0,fade)[:,None]**1.5; mix*=.89
w=wave.open(sys.argv[1],'wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes((mix*32767).astype('<i2').tobytes()); w.close()
print('seconds',N/SR,'peak',np.abs(mix).max())
