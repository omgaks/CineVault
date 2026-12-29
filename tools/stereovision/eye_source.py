"""How good is one eye of a packed 1080p film against a flat 1080p film at the same bitrate? Usage: python3 eye_source.py"""
import numpy as np, cv2, fixtures as fx
from bench import luma, ssim
db=lambda a,b:-10*np.log10(np.mean((luma(a)-luma(b))**2)+1e-12)
def det(o,b):
    hp=lambda x:x-cv2.GaussianBlur(x,(0,0),1.6); a,c=hp(luma(o)),hp(luma(b)); return float((a*c).sum()/(c*c).sum())
for k in ('photos','film','unseen'):
    st=fx.layers(k); fr=[fx.render(k,t,st) for t in range(12)]
    flat=[fx.to8(l) for l,*_ in fr]; pk=[fx.pack(l,r) for l,r,*_ in fr]
    for br in ('1500k','2120k','3500k','6000k','8750k','13900k'):
        a,ra=fx.encode_decode(flat,['-b:v',br]); b,rb=fx.encode_decode(pk,['-b:v',br])
        e=lambda p:cv2.resize(p[:,:960],(1920,1080),interpolation=cv2.INTER_CUBIC)
        i=(6,9); print(f'{k:7} asked {br:7} 2D film: {ra:5.1f} Mbps {np.mean([db(a[t],flat[t]) for t in i]):6.2f} dB detail {np.mean([det(a[t],flat[t]) for t in i]):.2f} | one eye of Half SBS: {rb:5.1f} Mbps {np.mean([db(e(b[t]),flat[t]) for t in i]):6.2f} dB detail {np.mean([det(e(b[t]),flat[t]) for t in i]):.2f}, codec error alone {np.mean([db(b[t],pk[t]) for t in i]):6.2f} dB',flush=True)
