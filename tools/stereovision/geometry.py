"""Gates: nothing moves, no eye sees the other, equal eyes stay equal, odd shapes work, no added shimmer.
Usage: python3 geometry.py [BALANCED|LITE] [a 3D look, such as SHARP]. A look is held against b16's Crystal, not against no enhancement."""
import sys, cv2, numpy as np
import fixtures as fx, shaders as sh
from bench import CHAINS, EXTRA, eyes, luma
from glrun import Gl
TIER = (sys.argv[1:] or ['BALANCED'])[0]; FULL = sh.rebuild(TIER)
BASE, NEW, U, REF = CHAINS['b14, Picture off'], CHAINS[TIER + ', Picture off'], sh.B14_OFF, 'b14'
if len(sys.argv) > 2:
    U = sh.recipe(sys.argv[2], 'HIGH', rebuilt=True); NEW = [*FULL, (sh.B14, 3840, 1080, U)]; REF = 'b16 Crystal'
WEAK = NEW if len(sys.argv) < 3 else [*FULL, (sh.B14, 3840, 1080, sh.recipe(sys.argv[2], 'LOW', rebuilt=True))]     # what the app sends for a 2 Mbps film
STEP = 0 if REF == 'b14' else 1      # PRISM itself, b16 included, rounds 0.2% of pixels one step apart between the eyes
same = lambda x, y: np.abs(x.astype(int) - y.astype(int)).max() <= STEP
STRICT = CHAINS['b14, Picture off'] if REF == 'b14' else [*FULL, (sh.b16(), 3840, 1080, sh.LOOKS_B16['SHARP'])]
def flow_x(a, b, pts, r=14):
    """Horizontal shift of a patch between the eyes, to about 0.02 px (correlation peak on a 0.05 px grid, then a parabola)."""
    out = []
    for x, y in pts:
        t = a[y-r:y+r+1, x-r:x+r+1]; s = np.arange(-19, 12, .05); base = b[y-r:y+r+1]
        xs = np.arange(x-r, x+r+1)[None] + s[:, None]; i = np.floor(xs).astype(int); f = (xs - i)[:, None]; g = lambda k: base[:, np.clip(i + k, 0, b.shape[1]-1)].transpose(1, 0, 2)
        p, q, u, v = g(-1), g(0), g(1), g(2); w = q + .5*f*(u - p + f*(2*p - 5*q + 4*u - v + f*(3*(q - u) + v - p)))
        e = ((w - w.mean((1, 2), keepdims=True) - t + t.mean()) ** 2).sum((1, 2)); k = int(np.clip(e.argmin(), 1, len(e)-2)); d = e[k-1] - 2*e[k] + e[k+1]
        out.append(-(s[k] + .05 * .5 * (e[k-1] - e[k+1]) / d if d else s[k]))
    return np.array(out)
if __name__ == '__main__':
    ok = True
    def check(name, good, text): global ok; ok &= bool(good); print(('PASS ' if good else 'FAIL ') + name + ': ' + text, flush=True)
    with Gl() as gl:
        run = lambda p, ch: gl.run(p, ch, EXTRA)
        film = fx.render('film', 5); drawn = fx.render('drawn', 5); rng = np.random.default_rng(1)
        for kind, (l, r, d, both) in (('film', film), ('drawn', drawn)):
            g = luma(fx.to8(l)); act = cv2.boxFilter(np.abs(cv2.Sobel(g, cv2.CV_32F, 1, 0)), -1, (29, 29)); flat = cv2.dilate(d, np.ones((33, 33))) - cv2.erode(d, np.ones((33, 33)))
            ys, xs = np.nonzero((flat < .01) & (cv2.erode(both.astype(np.uint8), np.ones((33, 33))) > 0) & (act > .06)); keep = (ys > 40) & (ys < 1040) & (xs > 60) & (xs < 1860); ys, xs = ys[keep], xs[keep]
            i = rng.choice(len(ys), 220, replace=False); pts = list(zip(xs[i], ys[i])); true = d[ys[i], xs[i]]
            for args in (None, ['-b:v', '2120k']):
                src = fx.pack(l, r) if args is None else fx.encode_decode([fx.pack(*fx.render(kind, t)[:2]) for t in range(3, 7)], args)[0][2]; res = {}; NOW = NEW if args is None else WEAK
                for n, ch in (('b14', BASE), ('rebuild', NOW)):
                    a, b = map(luma, eyes(run(src, ch))); res[n] = np.abs(flow_x(a, b, pts) - true)
                # both eyes at the same point of the scene, by the true depth: what differs there is rivalry the eyes would feel
                gx, gy = np.meshgrid(np.arange(1920, dtype=np.float32), np.arange(1080, dtype=np.float32)); seen = cv2.erode(both.astype(np.uint8), np.ones((5, 5))) > 0
                apart = lambda ch: (lambda o: float(np.sqrt(((o[0] - cv2.remap(o[1], gx - np.float32(d), gy, cv2.INTER_LINEAR))[seen] ** 2).mean()) * 255))([np.float32(luma(v)) for v in eyes(run(src, ch))]); u, v = apart(STRICT), apart(NOW)
                check(f'eyes agree, {kind}, {"as made" if args is None else "2.1 Mbps"}', v <= u * 1.05, f'difference at the same scene point {REF} {u:.2f}, now {v:.2f} of 255')
                q = {n: np.percentile(e, [50, 90, 99]).round(3).tolist() for n, e in res.items()}
                check(f'depth kept, {kind}, {"as made" if args is None else "2.1 Mbps"}', q['rebuild'][0] <= .25 and q['rebuild'][0] <= q['b14'][0] + .02, f'error px 50/90/99%: b14 {q["b14"]}, rebuild {q["rebuild"]} ({len(pts)} places)')
        o = run(np.hstack([np.zeros((1080, 960, 3), np.uint8), np.full((1080, 960, 3), 255, np.uint8)]), NEW); check('no light crosses the eyes', o[:, :1920].max() == 0 and o[:, 1920:].min() == o[:, 1920:].max(), f'black eye max {o[:, :1920].max()}, white eye min {o[:, 1920:].min()}')
        l = fx.to8(fx.squeeze(film[0])); o = run(np.hstack([l, l]), NEW).astype(int); check('same picture in both eyes stays the same', same(o[:, :1920], o[:, 1920:]), f'largest difference {np.abs(o[:, :1920] - o[:, 1920:]).max()}')
        a = run(fx.pack(*film[:2]), NEW); b = run(fx.pack(film[1], film[0]), NEW); check('eyes swapped in = eyes swapped out', same(a[:, :1920], b[:, 1920:]) and same(a[:, 1920:], b[:, :1920]), f'within {STEP} of 255')
        sw = [*FULL, (sh.B14, 3840, 1080, dict(U, uSwap=1))]; check('Eye Swap button', same(run(fx.pack(*film[:2]), sw)[:, :1920], a[:, 1920:]), f'within {STEP} of 255')
        still = [*FULL, (sh.B14, 3840, 1080, dict(U, uDeband=0, uToneOn=0))]; a = run(fx.pack(*film[:2]), still)      # without dither, which isn't mirrored
        m = run(fx.pack(film[0][:, ::-1], film[1][:, ::-1]), still).astype(int); d = np.abs(m[:, :1920][:, ::-1] - a[:, :1920]); check('no left/right preference', d.mean() < .1, f'mirrored film differs by {d.mean():.3f} of 255 on average')
        for w, h, aspect in ((1916, 1078, 16/9), (1920, 800, 2.4), (1280, 720, 16/9), (1918, 1080, 16/9), (1920, 804, 2.39)):
            ew = w // 2; e = [fx.to8(cv2.resize(x, (ew, h), interpolation=cv2.INTER_AREA)) for x in film[:2]]; p = np.hstack(e); ratio = aspect / (16/9); vp = dict(U, uViewport=[min(1, ratio), min(1, 1/ratio), 0, 0])
            o1 = run(p, [(sh.B14, 3840, 1080, vp)]); o2 = run(p, [*sh.rebuild(TIER, w, h), (sh.B14, 3840, 1080, vp)]); g1, g2 = luma(o1), luma(o2); s = [cv2.phaseCorrelate(g1[:, k:k+1920].astype(np.float64), g2[:, k:k+1920].astype(np.float64))[0] for k in (0, 1920)]
            # bars are whole rows or columns of black; a single dark pixel inside the picture is not one
            z = lambda o: (np.nonzero(o.max((1, 2)) == 0)[0].tolist(), np.nonzero(o.max((0, 2)) == 0)[0].tolist()); check(f'{w}x{h}', max(abs(v) for q in s for v in q) < .06 and z(o1) == z(o2), f'moved {np.round(s, 3).tolist()} px against b14, same {len(z(o1)[0])} black rows and {len(z(o1)[1])} columns')
        for kind in ('film', 'drawn', 'grain'):
            fr = [fx.render(kind, t)[:2] for t in range(4, 9)]; src = fx.encode_decode([fx.pack(*f) for f in fr], ['-b:v', '2120k'])[0]; res = {}
            for n, ch in (('b14', BASE), ('b14 Natural', CHAINS['b14 Natural']), *([(REF, STRICT)] if REF != 'b14' else []), ('rebuild', WEAK)):
                o = [luma(run(s, ch)[:, :1920]) for s in src]; t = [luma(fx.to8(f[0])) for f in fr]; res[n] = float(np.mean([np.sqrt((((o[i] - o[i-1]) - (t[i] - t[i-1])) ** 2).mean()) for i in range(1, 5)])) * 255
            check(f'shimmer, {kind}', res['rebuild'] <= max(res[REF] * 1.05, res['b14 Natural']), '  '.join(f'{k} {v:.2f}' for k, v in res.items()) + ' (false change between frames, of 255)')
    raise SystemExit(0 if ok else 1)
