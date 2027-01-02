"""M1/M2: candidates against the known sharp picture, per eye, at the glasses' 1920x1080 per eye."""
import sys, cv2, numpy as np
import fixtures as fx, shaders as sh
from glrun import Gl
OW, OH = 3840, 1080
BAL, LITE, M2, EXTRA = sh.rebuild(), sh.rebuild('LITE'), sh.milestone2()[0], sh.extra()          # Half -> Full side by side, then the app's own pass
CHAINS = {
    'bilinear': [(sh.LINEAR, OW, OH, {})],
    'bicubic': [(sh.BICUBIC, OW, OH, {})],
    'b14, Picture off': [(sh.B14, OW, OH, sh.B14_OFF)],
    'b14 Auto (63%)': [(sh.B14, OW, OH, sh.B14_AUTO)],
    'b14 Natural': [(sh.B14, OW, OH, sh.B14_FILM)],
    'b14 Crystal': [(sh.B14, OW, OH, sh.B14_CRYSTAL)],
    'b14 Anime': [(sh.B14, OW, OH, sh.B14_ANIME)],
    'Lanczos': [(sh.LANCZOS, OW, OH, {})],
    'EASU': [(sh.easu(), OW, OH, {})],
    'Lanczos + RCAS': [(sh.LANCZOS, OW, OH, {}), (sh.RCAS, OW, OH, dict(uSharp=.6))],
    'M2, Picture off': [*M2, (sh.B14, OW, OH, sh.B14_OFF)],
    'LITE, Picture off': [*LITE, (sh.B14, OW, OH, sh.B14_OFF)],
    'BALANCED, Picture off': [*BAL, (sh.B14, OW, OH, sh.B14_OFF)],
    'M2 + Natural': [*M2, (sh.B14, OW, OH, sh.B14_FILM)],
    'LITE + Natural': [*LITE, (sh.B14, OW, OH, sh.B14_FILM)],
    'BALANCED + Natural': [*BAL, (sh.B14, OW, OH, sh.B14_FILM)],
    'M2 + Crystal': [*M2, (sh.B14, OW, OH, sh.B14_CRYSTAL)],
    'LITE + Crystal': [*LITE, (sh.B14, OW, OH, sh.B14_CRYSTAL)],
    'BALANCED + Crystal': [*BAL, (sh.B14, OW, OH, sh.B14_CRYSTAL)],
    'M2 + Anime': [*M2, (sh.B14, OW, OH, sh.B14_ANIME)],
    'LITE + Anime': [*LITE, (sh.B14, OW, OH, sh.B14_ANIME)],
    'BALANCED + Anime': [*BAL, (sh.B14, OW, OH, sh.B14_ANIME)],
}
OLD = {   # the first round, kept for the record: `python3 bench.py rejected film`
    'slant search': [(sh.SLANT, OW, OH, dict(uSlantCost=.02))],
    'clean + Lanczos': [(sh.CLEAN, 1920, 1080, dict(uSigma=.03)), (sh.LANCZOS, OW, OH, {})],
    'clean + Lanczos + RCAS': [(sh.CLEAN, 1920, 1080, dict(uSigma=.03)), (sh.LANCZOS, OW, OH, {}), (sh.RCAS, OW, OH, dict(uSharp=.8))],
}
luma = lambda a: a.astype(np.float32) @ np.float32([.2126, .7152, .0722]) / 255
def ssim(a, b):
    g = lambda x: cv2.GaussianBlur(x, (11, 11), 1.5); ma, mb = g(a), g(b); va, vb, c = g(a*a) - ma*ma, g(b*b) - mb*mb, g(a*b) - ma*mb
    return float((((2*ma*mb + 1e-4) * (2*c + 9e-4)) / ((ma*ma + mb*mb + 1e-4) * (va + vb + 9e-4))).mean())
def score(o, ref):
    """dB, SSIM, 'detail' = share of the true fine detail that is present, 'junk' = fine detail that isn't true, both against the truth, and
    overshoot past the local range of the truth (halo)."""
    a, b = luma(o), luma(ref); hp = lambda x: x - cv2.GaussianBlur(x, (0, 0), 1.6); ha, hb = hp(a), hp(b); e = float((hb*hb).sum()); g = float((ha*hb).sum()) / e
    k = np.ones((5, 5), np.uint8); over = np.maximum(a - cv2.dilate(b, k), cv2.erode(b, k) - a)
    return np.array([-10*np.log10(np.mean((o.astype(np.float32) - ref) ** 2) / 65025), ssim(a, b), g, float(np.sqrt(((ha - g*hb) ** 2).sum() / e)), 255*float(np.mean(np.maximum(over, 0)))])
def eyes(o): return o[:, :o.shape[1]//2], o[:, o.shape[1]//2:]

if __name__ == '__main__':
    args_ = sys.argv[1:]; chains = OLD if 'rejected' in args_ else CHAINS; only = [a for a in args_ if a != 'rejected'] or ['film', 'photos', 'drawn', 'grain', 'dark']; n, pick = 12, (6, 9)
    with Gl() as gl:
        for kind in only:
            st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(n)]; packed = [fx.pack(l, r) for l, r, *_ in fr]
            for label, args in (('uncompressed', None), ('Avatar rate 2.1 Mbps', ['-b:v', '2120k'])):
                src, rate = (packed, 0) if args is None else fx.encode_decode(packed, args)
                print(f'\n{kind} | {label} (real {rate:.1f} Mbps)      dB    SSIM   detail  junk  halo')
                for name, ch in chains.items():
                    r = np.mean([score(e, fx.to8(ref)) for t in pick for e, ref in zip(eyes(gl.run(src[t], ch, EXTRA)), fr[t][:2])], 0)
                    print(f'  {name:26}{r[0]:7.2f} {r[1]:7.4f} {r[2]:7.3f} {r[3]:6.3f} {r[4]:5.2f}', flush=True)
