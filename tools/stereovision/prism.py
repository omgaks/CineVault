"""The rebuild together with each PRISM look, at full and reduced strength. Usage: python3 prism.py photos film unseen dark"""
import sys, numpy as np
# Keep the original whole-look sweep for reproducing the research. Isolate sharpening for b15.
sharp_only = '--sharp-only' in sys.argv
if sharp_only:
    sys.argv.remove('--sharp-only')
key = 'uSharpen' if sharp_only else 'uAmount'
print('Sweeping', key)
import fixtures as fx, shaders as sh
from bench import BAL, LITE, EXTRA, score, eyes
FULL = LITE if '--lite' in sys.argv else BAL
if '--lite' in sys.argv: sys.argv.remove('--lite')
from glrun import Gl
LOOKS = {'Picture off': sh.B14_OFF, 'Auto 63%': sh.B14_AUTO, 'Natural': sh.B14_FILM, 'Crystal': sh.B14_CRYSTAL, 'Anime': sh.B14_ANIME}
with Gl() as gl:
    for kind in sys.argv[1:] or ['photos', 'film', 'unseen', 'dark']:
        st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(8)]; src = fx.encode_decode([fx.pack(l, r) for l, r, *_ in fr], ['-b:v', '2120k'])[0][6]
        run = lambda ch: np.mean([score(e, fx.to8(r)) for e, r in zip(eyes(gl.run(src, ch, EXTRA)), fr[6][:2])], 0)
        print(f'\n{kind}, 2 Mbps            dB    SSIM   detail  junk  halo')
        for name, u in LOOKS.items():
            rows = [('b14', [(sh.B14, 3840, 1080, u)])] + [(f'rebuild x{k}', [*FULL, (sh.B14, 3840, 1080, {**u, key: u[key] * k})]) for k in ((1,) if name == 'Picture off' else ((1, .75) if sharp_only else (1, .75, .5)))]
            for n, ch in rows: r = run(ch); print(f'  {name:12}{n:14}{r[0]:7.2f} {r[1]:7.4f} {r[2]:7.3f} {r[3]:6.3f} {r[4]:5.2f}', flush=True)
