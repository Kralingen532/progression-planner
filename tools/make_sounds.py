"""
Makes the celebration sounds in src/main/resources/com/progressionplanner (needs numpy):
    python3 tools/make_sounds.py
The sounds are made from scratch here (a brass-like fanfare with bells), so they are free to use.
"""
import numpy as np, wave
OUT='src/main/resources/com/progressionplanner/'
SR=44100; rng=np.random.default_rng(7)
def env(t,a,d,sus=0.0,rel=None):
    e=np.minimum(1,t/a)*(sus+(1-sus)*np.exp(-d*t))
    if rel: e*=np.clip((t[-1]-t)/rel,0,1)
    return e
def brass(f,d,vol=0.5,rel=0.08,dec=3):
    t=np.arange(int(SR*d))/SR
    fm=f*(1+0.006*np.sin(2*np.pi*5.5*t)*np.minimum(1,t/0.15))
    ph=2*np.pi*np.cumsum(fm)/SR
    s=sum((0.9**k)/k*np.sin(k*ph) for k in range(1,9))
    return vol*s*env(t,0.02,dec,sus=0.55,rel=rel)
def bell(f,d,vol=0.3):
    t=np.arange(int(SR*d))/SR
    s=np.sin(2*np.pi*f*t)+0.4*np.sin(2*np.pi*f*2.76*t)+0.2*np.sin(2*np.pi*f*5.4*t)
    return vol*s*env(t,0.002,7)
def mix(parts,total):
    out=np.zeros(int(SR*total))
    for st,sig in parts:
        i=int(SR*st); n=min(len(sig),len(out)-i); out[i:i+n]+=sig[:n]
    return out
def save(name,sig):
    sig=np.tanh(1.2*sig/np.max(np.abs(sig))); sig=sig/np.max(np.abs(sig))*0.85
    fade=int(SR*0.03); sig[-fade:]*=np.linspace(1,0,fade)
    with wave.open(name,'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((sig*32767).astype(np.int16).tobytes())
def sparkle(start,n,span,lo=1500,hi=3200):
    return [(start+rng.random()*span, bell(rng.uniform(lo,hi),0.5,0.12)) for _ in range(n)]
G4,C5,E5,G5,C6=392.0,523.25,659.25,783.99,1046.5
p=[(0,brass(G4,0.12)),(0.12,brass(C5,0.12)),(0.24,brass(E5,0.12)),(0.36,brass(G5,1.7,0.55,rel=0.9,dec=2)),(0.36,brass(C5,1.7,0.25,rel=0.9,dec=2))]
p+=sparkle(0.4,10,1.2)
save(OUT+'goal_reached.wav',mix(p,2.3))
p=[(i*0.09,brass(f,0.1,0.45)) for i,f in enumerate([C5,E5,G5,C6])]
t0=0.45
for i in range(3): p.append((t0+i*0.13,brass(G5,0.11,0.5)))
t1=t0+0.42
for f,v in [(C6,0.5),(G5,0.3),(E5,0.3),(C5,0.3)]: p.append((t1,brass(f,1.9,v)))
p+=sparkle(t1,14,1.6)
save(OUT+'plan_completed.wav',mix(p,3.2))
