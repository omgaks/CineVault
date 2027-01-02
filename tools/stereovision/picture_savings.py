"""What each saving in the picture pass does to the picture: visible change (FLIP at the glasses' 49 pixels a degree, x1000), fidelity, and
banding in smooth areas, on scenes and real photographs. Usage: python3 picture_savings.py DIR_WITH_ALOE"""
import sys, cv2, numpy as np
import fixtures as fx, shaders as sh, heldout as ho
from bench import EXTRA, BAL, eyes, score, luma
from looks import flip, noise
from glrun import Gl
from picture_cost import EXACT, NEAR, scaled
def swap2(s): return s.replace(' if(uDeband>0.01){', ' if(uDeband>9.0){')      # both repair steps left out, the dither against banding kept
def sky():
    """Slow dark and bright gradients with a little moving grain: where banding shows."""
    out = []; y, x = np.mgrid[0:1080, 0:1920].astype(np.float32)
    for t in range(8):
        b = np.stack([.10 + .10 * y / 1080 + .03 * np.sin(x / 700 + t * .05), .13 + .13 * y / 1080, .22 + .22 * y / 1080 + .03 * np.cos(x / 900)], -1); out.append((b, np.roll(b, -4, 1)))
    return out
def steps(o, ref): a, b = luma(o), luma(ref); g = lambda v: cv2.GaussianBlur(v, (0, 0), 1.2); d = np.abs(np.diff(g(a), axis=0)) - np.abs(np.diff(g(b), axis=0)); return 255 * float(np.maximum(d, 0).mean())
if __name__ == '__main__':
    P = ho.pairs(sys.argv[1]); S = {'real stereo photos': [ho.frame(P, t) for t in range(8)], 'free photos': [fx.render('photos', t, fx.layers('photos'))[:2] for t in range(8)], 'dark scene': [fx.render('dark', t, fx.layers('dark'))[:2] for t in range(8)], 'smooth sky': sky()}
    with Gl() as gl:
        for name, fr in S.items():
            for asked, q in (('2120k', 'LOW'), ('13900k', 'HIGH')):
                d, rate = ho.codec([fx.pack(*f) for f in fr], ['-c:v', 'libx264', '-preset', 'medium', '-b:v', asked]); u = sh.recipe('ADAPTIVE', q, 'FILM', True)
                arms = {'Auto now': (sh.B14, u), 'one-to-one shortcut': (EXACT, u), 'protection today': (sh.B14, scaled(u, .65)), 'near clarity': (NEAR, u), 'no clarity': (EXACT, dict(u, uClarity=0.)), 'no gradient repair': (EXACT, dict(u, uDeband=0.)), 'repair off, dither kept': (swap2(EXACT), u)}
                pic = {n: eyes(gl.run(d[6], [*BAL, (s, 3840, 1080, k)], EXTRA)) for n, (s, k) in arms.items()}; T = [fx.to8(e) for e in fr[6]]; print(f'\n{name}, {rate:.1f} Mbps, source counted as {q}      visible change   dB   SSIM   noise  false steps')
                for n, o in pic.items(): s = np.mean([score(e, t) for e, t in zip(o, T)], 0); print(f'  {n:26}{flip(pic["Auto now"][0], o[0]):10.2f}     {s[0]:6.2f} {s[1]:.4f} {noise(o[0], T[0]):6.2f} {steps(o[0], T[0]):8.3f}', flush=True)
