"""PRISM and the rebuild together: order, strength, detail, and one fused pass. Usage: python3 combine.py [photos film unseen]"""
import sys, re, numpy as np
import fixtures as fx, shaders as sh
from bench import BAL, LITE, EXTRA, score, eyes, luma
from glrun import Gl
fit = lambda u: (sh.B14, 3840, 1080, u); N, C, OFF = sh.B14_FILM, sh.B14_CRYSTAL, sh.B14_OFF
# Lite inside the app's own fit pass: at exactly twice the width its four-column curve becomes our six columns.
w = [float(x) for x in re.findall(r'\* (-?[\d.]+)', re.search(r'vec3 v = (.*?);', LITE[-1][0]).group(1))]
FUSED = re.sub(r'vec3 cubicX\(vec2 uv\)\{.*?\n\}', f'''vec3 cubicX(vec2 uv){{ float x=uv.x/uTexel.x,c=floor(x),way=x<c+0.5?1.0:-1.0;
 #define T(i) eyeSample(vec2((c+0.5+way*(i))*uTexel.x,uv.y)).rgb
 vec3 a=T(-2.0),b=T(-1.0),e=T(0.0),d=T(1.0),l=min(b,e),h=max(b,e),s=0.15*(max(h,max(a,d))-min(l,min(a,d)));
 return clamp(T(-3.0)*{w[0]}+a*{w[1]}+b*{w[2]}+e*{w[3]}+d*{w[4]}+T(2.0)*{w[5]},max(l-s,0.0),min(h+s,1.0)); }}''', sh.B14, flags=re.S); assert '#define T' in FUSED
CH = {'1 original': [fit(OFF)], '2 PRISM Natural': [fit(N)], '2 PRISM Crystal': [fit(C)], '3 Balanced alone': [*BAL, fit(OFF)], '3 Lite alone': [*LITE, fit(OFF)],
      '4 Balanced + Natural': [*BAL, fit(N)], '4 Balanced + Crystal': [*BAL, fit(C)], '4 Lite + Natural': [*LITE, fit(N)],
      '5 Balanced + Natural, sharpen x0.5': [*BAL, fit(dict(N, uSharpen=.25))], '5 Balanced + Natural, sharpen 0': [*BAL, fit(dict(N, uSharpen=0))], '5 Balanced + Crystal, sharpen x0.5': [*BAL, fit(dict(C, uSharpen=.45))],
      '6 Balanced + Natural, detail x2 sharpen x0.5': [*BAL, fit(dict(N, uMovieDetail=.199, uSharpen=.25))], '6 Balanced + Crystal, ceiling off': [*BAL, fit(dict(C, uMovieSharpenCeiling=1.))],
      'order: Natural first, then Balanced': [(sh.B14, 1920, 1080, dict(N, uLayout=0)), *BAL, fit(OFF)], 'fused: Lite inside the fit pass': [(FUSED, 3840, 1080, OFF)], 'fused: Lite inside Natural': [(FUSED, 3840, 1080, N)]}
if __name__ == '__main__':
    with Gl() as gl:
        for kind in sys.argv[1:] or ['photos', 'film', 'unseen']:
            st = fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(8)]; pk = [fx.pack(l, r) for l, r, *_ in fr]
            for asked in ('2120k', '13900k'):
                d, real = fx.encode_decode(pk, ['-b:v', asked]); print(f'\n{kind}, {real:.1f} Mbps' + ' ' * 28 + 'dB    SSIM   detail  junk  halo'); O = {}
                for n, ch in CH.items():
                    if n.startswith('order'): ch = [ch[0]] + [(f.replace('uOrig;', 'uUnused;').replace('uOrigTexel', 'uTexel') if i == -1 else f, *r) for i, (f, *r) in enumerate(ch[1:])]
                    if n.startswith('order'): half = gl.run(d[6], ch[:1], EXTRA); O[n] = gl.run(half, ch[1:], EXTRA)
                    else: O[n] = gl.run(d[6], ch, EXTRA)
                    r = np.mean([score(e, fx.to8(t)) for e, t in zip(eyes(O[n]), fr[6][:2])], 0); print(f'  {n:46}{r[0]:6.2f} {r[1]:7.4f} {r[2]:7.3f} {r[3]:6.3f} {r[4]:5.2f}', flush=True)
                diff = lambda a, b: float(np.abs(luma(O[a]) - luma(O[b])).mean() * 255); print(f"  Crystal against Natural: {diff('2 PRISM Crystal', '2 PRISM Natural'):.2f} of 255 apart; Natural against original: {diff('2 PRISM Natural', '1 original'):.2f}; Balanced against original: {diff('3 Balanced alone', '1 original'):.2f}")
