"""The 3D looks: how visibly they differ on the glasses, and what each costs in fidelity. Usage: python3 looks.py [photos film unseen dark] [--image out.png]
FLIP (BSD-3, research only: pip install flip-evaluator) scores visible difference for an eye at the glasses' 49 pixels per degree."""
import sys, cv2, numpy as np
import fixtures as fx, shaders as sh
from bench import BAL, LITE, EXTRA, score, eyes, luma
from glrun import Gl
import flip_evaluator
PPD, OLD = 49., sh.b16(); NAMES = dict(ADAPTIVE='3D Auto', NATURAL='Natural 3D', CINEMA='Cinema 3D', SHARP='Crystal 3D', COMFORT='Comfort')
def flip(a, b): return 1000 * flip_evaluator.evaluate(a.astype(np.float32) / 255, b.astype(np.float32) / 255, 'LDR', inputsRGB=True, applyMagma=False, computeMeanError=True, parameters={'ppd': PPD})[1]
def bands(o, ref, edges=((2, 4), (4, 8), (8, 12), (12, 25))):
    """Contrast against [ref] by fineness in cycles per degree. The eye is best at about 2 to 8; one Half SBS eye ends at 12."""
    f = lambda x: np.abs(np.fft.rfft2((x - x.mean()) * np.outer(np.hanning(x.shape[0]), np.hanning(x.shape[1])))) ** 2; A, B = f(luma(o)), f(luma(ref))
    r = np.hypot(np.fft.fftfreq(o.shape[0])[:, None], np.fft.rfftfreq(o.shape[1])[None]) * PPD; return [float(np.sqrt(A[(r >= l) & (r < h)].sum() / B[(r >= l) & (r < h)].sum())) for l, h in edges]
def halo(o, ref): k = np.ones((25, 25), np.uint8); a, b = luma(o), luma(ref); return 255 * float(np.maximum(np.maximum(a - cv2.dilate(b, k), cv2.erode(b, k) - a), 0).mean())
def noise(o, true):
    """Coding noise left where the true picture is flat."""
    b = luma(true); g = lambda x, s: cv2.GaussianBlur(x, (0, 0), s); m = np.sqrt(np.maximum(g(b * b, 5) - g(b, 5) ** 2, 0)) < .004; a = luma(o) - b; hp = a - g(a, 8); return 255 * float(np.sqrt((hp[m] ** 2).mean())) if m.sum() > 2000 else float('nan')
fit = lambda u, f=sh.B14: (f, 3840, 1080, u); old = lambda n, **k: fit(dict(sh.LOOKS_B16[n], **k), OLD)
def chains(q, content='FILM'):
    new = lambda n, r: fit(sh.recipe(n, q, content, r))
    return {'1 original': [fit(sh.B14_OFF)], '2 b16 Natural': [old('NATURAL')], '3 b16 Crystal': [old('SHARP')], '4 Lite': [*LITE, fit(sh.B14_OFF)], '5 Balanced': [*BAL, fit(sh.B14_OFF)],
            '6 Balanced + b16 Natural': [*BAL, old('NATURAL')], '6 Balanced + b16 Crystal': [*BAL, old('SHARP')], '6 Balanced + b16 Cinema': [*BAL, old('CINEMA')], '6 Balanced + b16 Comfort': [*BAL, old('COMFORT')],
            '7 Balanced + b16 Natural, half sharpening': [*BAL, old('NATURAL', uSharpen=.25)], '7 Balanced + b16 Crystal, half sharpening': [*BAL, old('SHARP', uSharpen=.45)],
            **{f'8 new {NAMES[n]}': [*BAL, new(n, True)] for n in NAMES}, '8 new Crystal 3D, no rebuild': [new('SHARP', False)], '8 new Crystal 3D on Lite': [*LITE, new('SHARP', True)]}
if __name__ == '__main__':
    args = sys.argv[1:]; img = args[args.index('--image') + 1] if '--image' in args else None; kinds = [a for a in args if not a.startswith('--') and a != img] or ['photos', 'film', 'unseen', 'dark']
    with Gl() as gl:
        for kind in kinds:
            st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(8)]; pk = [fx.pack(l, r) for l, r, *_ in fr]
            for asked, q in (('2120k', 'LOW'), ('13900k', 'HIGH')):
                d, real = fx.encode_decode(pk, ['-b:v', asked]); T = [fx.to8(x) for x in fr[6][:2]]; O = {n: eyes(gl.run(d[6], c, EXTRA)) for n, c in chains(q, 'ANIME' if kind in ('unseen', 'drawn') else 'FILM').items()}
                off = O['1 original'][0]; nat = {'b16': O['6 Balanced + b16 Natural'][0], 'new': O['8 new Natural 3D'][0]}
                print(f'\n{kind}, {real:.1f} Mbps' + ' ' * 24 + 'visible change:   contrast by fineness      against the true picture\n' + ' ' * 44 + 'original Natural   2-4   4-8  8-12 12-25    dB    SSIM  detail  junk  halo wide noise')
                for n, (a, b) in O.items():
                    s = np.mean([score(x, t) for x, t in zip((a, b), T)], 0); print(f'  {n:44}{flip(off, a):6.0f}{flip(nat["new" if "new" in n else "b16"], a):8.0f}  ' + ' '.join(f'{v:5.2f}' for v in bands(a, off)) + f'  {s[0]:6.2f} {s[1]:7.4f} {s[2]:6.3f} {s[3]:6.3f} {s[4]:5.2f} {halo(a, T[0]):4.2f} {noise(a, T[0]):5.2f}', flush=True)
                if img: np.savez_compressed(f'{img}.{kind}.{asked}.npz', truth=T[0], **{n: o[0] for n, o in O.items()})
