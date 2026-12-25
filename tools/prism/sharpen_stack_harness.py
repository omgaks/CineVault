# PRISM-03 host harness (research only, not shipped): shader-faithful scalar ports of the b12
# CAS-style sharpen (PictureShader.kt 310-322), Anime4K DoG (PictureAnime4kUpscaleEffect.kt 106-137)
# and a bilinear 2x resample, on synthetic fixtures only. Run: python3 tools/prism/sharpen_stack_harness.py
import numpy as np
rng=np.random.default_rng(7)
def cas(img,s):
    p=np.pad(img,1,mode='edge'); e=img
    b=p[:-2,1:-1];h=p[2:,1:-1];d=p[1:-1,:-2];f=p[1:-1,2:]
    mn=np.minimum.reduce([b,d,e,f,h]);mx=np.maximum.reduce([b,d,e,f,h])
    amp=np.sqrt(np.clip(np.minimum(mn,1-mx)/np.maximum(mx,1e-4),0,1))
    peak=-1/(9+(4-9)*s); w=amp*peak
    return np.clip((b*w+d*w+f*w+h*w+e)/(1+4*w),0,1)
def dog(img):
    k=np.array([0.06136,0.24477,0.38774,0.24477,0.06136]); p=np.pad(img,2,mode='edge')
    g=np.zeros_like(img); mn=img.copy(); mx=img.copy()
    for y in range(5):
        for x in range(5):
            v=p[y:y+img.shape[0],x:x+img.shape[1]]; g+=v*k[y]*k[x]; mn=np.minimum(mn,v); mx=np.maximum(mx,v)
    return np.clip(np.clip(img+(img-g)*0.8,mn,mx),0,1)
def up2(img):
    h,w=img.shape; ys=(np.arange(2*h)+0.5)/2-0.5; xs=(np.arange(2*w)+0.5)/2-0.5
    y0=np.clip(np.floor(ys).astype(int),0,h-1); x0=np.clip(np.floor(xs).astype(int),0,w-1)
    y1=np.clip(y0+1,0,h-1); x1=np.clip(x0+1,0,w-1); fy=np.clip(ys-y0,0,1)[:,None]; fx=np.clip(xs-x0,0,1)[None,:]
    a=img[y0][:,x0];b=img[y0][:,x1];c=img[y1][:,x0];d=img[y1][:,x1]
    return a*(1-fy)*(1-fx)+b*(1-fy)*fx+c*fy*(1-fx)+d*fy*fx
flat=np.full((64,64),0.45); sigma=0.02; noise=rng.normal(0,sigma,flat.shape); grainy=np.clip(flat+noise,0,1)
def gain(f):
    return np.std(f(grainy)-f(flat))/ (sigma*1.0)
chains={
 'identity':lambda i:i,
 'cas(0.5)':lambda i:cas(i,0.5),
 'up2':lambda i:up2(i),
 'up2+dog':lambda i:dog(up2(i)),
 'cas+up2+dog (b12 order)':lambda i:dog(up2(cas(i,0.5))),
 'up2+cas (one sharpener after resolve)':lambda i:cas(up2(i),0.5),
}
for k,f in chains.items(): print(f"{k:40s} grain gain {gain(f):.3f}")
# edge: 10-90 rise width after chain on step edge
step=np.tile(np.r_[np.full(16,0.2),np.full(16,0.8)],(8,1))
def rise(f,scale):
    r=f(step)[4]; lo,hi=r.min(),r.max(); a=np.argmax(r>lo+0.1*(hi-lo)); b=np.argmax(r>lo+0.9*(hi-lo)); return (b-a)/scale
for k,f,s in [('up2',up2,2),('up2+dog',lambda i:dog(up2(i)),2),('cas+up2+dog',lambda i:dog(up2(cas(i,0.5))),2),('up2+cas',lambda i:cas(up2(i),0.5),2)]:
    print(f"{k:20s} 10-90% edge width (source px) {rise(f,s):.2f}")
print("--- edge max slope (per source px; higher = crisper)")
for k,f,s in [('up2',up2,2),('up2+dog',lambda i:dog(up2(i)),2),('cas+up2+dog',lambda i:dog(up2(cas(i,0.5))),2),('up2+cas',lambda i:cas(up2(i),0.5),2)]:
    r=f(step)[4]; print(f"{k:20s} {np.max(np.abs(np.diff(r)))*s:.3f}  over/undershoot {max(r.max()-0.8,0.2-r.min()):.4f}")
