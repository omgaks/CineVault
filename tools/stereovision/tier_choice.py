"""When does Balanced beat Lite where it can be seen? Same frame, same look (Auto), both tiers, on every scene and on real stereo photographs that took
no part in the design. Usage: python3 tier_choice.py DIR_WITH_ALOE"""
import sys, numpy as np
import fixtures as fx, shaders as sh, heldout as ho
from bench import EXTRA, BAL, LITE, eyes, score
from looks import flip
from glrun import Gl
if __name__ == '__main__':
    P = ho.pairs(sys.argv[1]); mk = lambda k: [fx.render(k, t, fx.layers(k))[:2] for t in range(8)]
    S = [('real stereo photos', 'FILM', [ho.frame(P, t) for t in range(8)])] + [(k, 'FILM', mk(k)) for k in ('photos', 'film', 'dark', 'grain')] + [(k, 'ANIME', mk(k)) for k in ('drawn', 'unseen')]
    print('visible = FLIP x1000 at the glasses; better = Balanced minus Lite, dB and SSIM against the truth')
    with Gl() as gl:
        for name, content, fr in S:
            for asked, q in (('2120k', 'LOW'), ('13900k', 'HIGH')):
                d, rate = ho.codec([fx.pack(*f) for f in fr], ['-c:v', 'libx264', '-preset', 'medium', '-b:v', asked]); T = [fx.to8(e) for e in fr[6]]; row = []
                for look in (None, 'ADAPTIVE'):
                    last = (sh.B14, 3840, 1080, sh.recipe(look, q, content, True) if look else sh.B14_OFF); O = {n: eyes(gl.run(d[6], c + [last], EXTRA)) for n, c in (('none', []), ('lite', LITE), ('bal', BAL))}
                    s = {n: np.mean([score(e, t) for e, t in zip(o, T)], 0) for n, o in O.items()}; f = lambda a, b: np.mean([flip(x, y) for x, y in zip(O[a], O[b])])
                    row.append(f'rebuild visible {f("none", "bal"):5.1f}  Balanced v Lite visible {f("lite", "bal"):5.1f}  better {s["bal"][0] - s["lite"][0]:+.2f} dB {s["bal"][1] - s["lite"][1]:+.4f}  false detail {s["lite"][3]:.3f} to {s["bal"][3]:.3f}')
                print(f'{name:19}{rate:5.1f} Mbps | no look: {row[0]}\n{"":30} | Auto:    {row[1]}', flush=True)
