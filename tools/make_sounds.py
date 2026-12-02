import numpy as np, os
from scipy.signal import butter, sosfiltfilt
fs=44100; DUR=30.0
rng=np.random.default_rng(20261202)
n=int(fs*DUR); t=np.arange(n)/fs

def white(n): return rng.standard_normal(n)
def pink(n):
    x=np.fft.rfft(rng.standard_normal(n)); f=np.fft.rfftfreq(n,1/fs); f[0]=f[1]
    return np.fft.irfft(x/np.sqrt(f),n)
def brown(n):
    x=np.fft.rfft(rng.standard_normal(n)); f=np.fft.rfftfreq(n,1/fs); f[0]=f[1]
    return np.fft.irfft(x/f,n)
def filt(x,lo=None,hi=None,order=4):
    if lo and hi:
        sos=butter(order,[lo/(fs/2),hi/(fs/2)],btype='band',output='sos')
    elif lo: sos=butter(order,lo/(fs/2),btype='high',output='sos')
    else: sos=butter(order,hi/(fs/2),btype='low',output='sos')
    return sosfiltfilt(sos,x)
def lfo(rate,phase=0,shape=1.0):
    v=np.sin(2*np.pi*rate*t+phase)
    return (0.5+0.5*v)**shape
def chirp(dst,t0,f0,f1,d,amp):
    i0=int(t0*fs); m=int(d*fs)
    if i0+m>len(dst): return
    tt=np.arange(m)/fs
    f=f0*(f1/f0)**(tt/d)
    ph=2*np.pi*np.cumsum(f)/fs
    env=np.hanning(m)
    dst[i0:i0+m]+=amp*env*np.sin(ph)
def bell(dst,t0,f,amp,dur,partials=(1,2.01,2.98,4.2)):
    i0=int(t0*fs); m=int(dur*fs)
    if i0+m>len(dst): return
    tt=np.arange(m)/fs
    env=np.exp(-tt*(3.2/dur))
    s=sum(np.sin(2*np.pi*f*p*tt+p)*1.0/(k+1.6) for k,(p) in enumerate(partials))
    dst[i0:i0+m]+=amp*env*s
def crackle(dst,rate,amp):
    for _ in range(int(rate*DUR)):
        t0=rng.uniform(0,DUR-0.05); d=rng.uniform(0.002,0.012)
        i0=int(t0*fs); m=int(d*fs); tt=np.arange(m)/fs
        dst[i0:i0+m]+=amp*rng.uniform(0.3,1)*np.exp(-tt*300)*rng.standard_normal(m)

def loopify(x,xf=2.0):
    k=int(xf*fs); out=x[:-k].copy()
    w=np.linspace(0,1,k)**1.5
    out[:k]=x[:k]*w + x[-k:]*(1-w)
    return out
def norm(x,target_db):
    x=x-np.mean(x)
    rms=np.sqrt(np.mean(x**2))+1e-12
    x=x*(10**(target_db/20)/rms)
    pk=np.max(np.abs(x))
    if pk>0.95: x*=0.95/pk
    return x

S={}
def add(i,name,cat,x,db):
    S[i]=(name,cat,norm(loopify(x),db))

# quiet -32 dBFS RMS
x=pink(n); x=filt(x,hi=800)*lfo(0.07,shape=1.6)+0.25*filt(pink(n),2000,6000)*lfo(0.05,1.1)
add('ocean-air','Ocean Air','quiet',x,-32)
x=0.8*filt(white(n),900,7000)*lfo(0.12,0.4,1.3); crackle(x,180,0.02)
add('soft-rain','Soft Rain','quiet',x,-33)
x=filt(brown(n),hi=420)*1.0
for _ in range(140): chirp(x,rng.uniform(0,DUR-0.1),4200,4600,0.05,0.02)
add('night-air','Night Air','quiet',x,-31)
x=filt(brown(n),hi=600)*lfo(0.06,2.0,1.8)+0.3*filt(pink(n),300,1500)*lfo(0.09,0.5)
add('distant-water','Distant Water','quiet',x,-32)
x=filt(pink(n),300,1400)*(0.5+0.5*lfo(0.11,0.9,2.0))+0.5*filt(white(n),2500,9000)*lfo(0.23,0.2,2.5)
add('wind-trees','Wind in Trees','quiet',x,-32)

# medium -26
x=filt(white(n),500,4500)*lfo(0.35,0.2,1.2)+0.4*filt(brown(n),hi=700)
add('river','River','medium',x,-26)
x=filt(brown(n),hi=500)*0.9; crackle(x,60,0.35)
add('fire','Fire','medium',x,-25)
x=filt(pink(n),hi=500)*0.25
for _ in range(90):
    t0=rng.uniform(0,DUR-0.4); f0=rng.uniform(2200,3800); chirp(x,t0,f0,f0*rng.uniform(1.2,1.7),rng.uniform(0.06,0.14),0.35)
add('birds-dawn','Birds at Dawn','medium',x,-26)
x=filt(pink(n),hi=450)*0.3+0.4*filt(white(n),2000,8000)*lfo(0.2,0.1,2.0)
for _ in range(60):
    t0=rng.uniform(0,DUR-0.4); f0=rng.uniform(1800,3200); chirp(x,t0,f0,f0*1.4,rng.uniform(0.05,0.12),0.28)
add('forest-morning','Forest Morning','medium',x,-26)
x=filt(pink(n),hi=350)*0.15
for _ in range(40): bell(x,rng.uniform(0,DUR-0.6),rng.uniform(320,900),rng.uniform(0.1,0.3),0.5,partials=(1,1.7,2.4))
add('bamboo','Bamboo','medium',x,-25)
x=filt(pink(n),hi=600)*0.12
for _ in range(30): bell(x,rng.uniform(0,DUR-1.2),rng.uniform(900,1800),rng.uniform(0.08,0.22),1.2,partials=(1,2.7,4.1,5.9))
add('wind-chimes','Wind Chimes','medium',x,-26)

# louder -20
x=filt(white(n),150,9000)*lfo(0.18,0.7,1.1)+0.6*filt(brown(n),hi=900)
add('waterfall','Waterfall','louder',x,-20)
x=filt(white(n),400,5000)*lfo(0.3,0.1,1.2)+0.35*filt(brown(n),hi=700)
for _ in range(55):
    t0=rng.uniform(0,DUR-0.4); f0=rng.uniform(2200,3600); chirp(x,t0,f0,f0*1.5,rng.uniform(0.05,0.12),0.2)
add('birds-river','Birds & River','louder',x,-21)
x=np.zeros(n)
for f0,ph in ((196.0,0),(246.9,0.3),(293.7,1.1),(392.0,2.0),(147.0,0.7)):
    x+=0.3*np.sin(2*np.pi*f0*t+ph)+0.2*np.sin(2*np.pi*f0*1.003*t+ph)
x=filt(x,hi=1800)*(0.55+0.45*lfo(0.05,0.2,1.5))+0.18*filt(pink(n),300,3000)*lfo(0.07,1.0)
add('morning-light','Morning Light','louder',x,-21)
x=filt(white(n),700,7000)*lfo(0.5,0.3,1.4)+0.5*filt(white(n),150,1200)*lfo(0.22,0.9)
add('stream','Stream','louder',x,-20)
x=filt(pink(n),hi=400)*0.06
for k in range(4): bell(x,k*7.4+0.6,523.25*(1 if k%2==0 else 1.5),0.5,4.0,partials=(1,2.0,3.0,4.16))
add('gentle-bell','Gentle Bell','louder',x,-21)

os.makedirs('sounds',exist_ok=True)
import json
meta=[]
for i,(name,cat,x) in S.items():
    pcm=(x*32767).astype('<i2')
    with open(f'sounds/{i}.wav','wb') as f:
        import wave
        w=wave.open(f,'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(fs)
        w.writeframes(pcm.tobytes()); w.close()
    meta.append({'id':i,'name':name,'category':cat})
    print('wrote',i,name,cat)
json.dump(meta,open('sounds/meta.json','w'),indent=1)
