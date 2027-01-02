"""M3: the same comparison with depth that has to be ESTIMATED from the compressed film, not given.

The estimator is deliberately generous: OpenCV semi-global matching at full width with a left/right check, far
heavier than a tablet could run per frame. If this doesn't pay, a cheaper one won't. Filters are fitted with
the estimated depth too, so they can learn how far to trust it. Uncertain places use this eye alone.
"""
import cv2, numpy as np
import ceiling as c, fixtures as fx
from bench import luma, score

def estimate(left, right):
    a, b = [cv2.resize(fx.to8(e), (1920, 1080), interpolation=cv2.INTER_CUBIC) for e in (left, right)]
    lo, n = -16, 48; k = dict(minDisparity=lo, numDisparities=n, blockSize=7, P1=8*49, P2=32*49, uniquenessRatio=8, speckleWindowSize=80, speckleRange=1, mode=cv2.STEREO_SGBM_MODE_SGBM_3WAY)
    d = cv2.StereoSGBM_create(**k).compute(a, b).astype(np.float32) / 16
    e = cv2.StereoSGBM_create(**k).compute(b[:, ::-1], a[:, ::-1]).astype(np.float32)[:, ::-1] / 16      # right eye's own answer
    x = np.clip((np.arange(1920)[None] - np.round(d)).astype(int), 0, 1919); sure = (d > lo) & (np.abs(np.take_along_axis(e, x, 1) - d) < .75)
    return np.where(sure, d, 0), sure

if __name__ == '__main__':
    for label, args in (('uncompressed', None), ('2.1 Mbps', ['-b:v', '2120k'])):
        tr = [m for s in (100, 101, 102, 103) for m in c.material('film', args, (6,), c.train_layers(s))]; F1 = c.fit(tr, 'one eye'); FT = c.fit(tr, 'stereo')
        est = []
        for m in tr: d, s = estimate(m['y'], m['other']); est.append(dict(m, d=d, both=s))
        FE = c.fit(est, 'stereo')
        for kind in ('film', 'drawn'):
            r = {}; err = []; bad = []
            for m in c.material(kind, args, (6, 9)):
                ref = c.grey(luma(fx.to8(m['ref']))); d, s = estimate(m['y'], m['other']); e = np.abs(d - m['d'])[s]; err.append(np.percentile(e, [50, 75, 90, 95])); bad.append([s.mean(), (e > 1).mean(), (s & ~m['both']).mean()])
                for n, o in (('one eye', c.apply(F1, m, 'one eye')), ('both eyes, true depth', c.apply(FT, m, 'stereo')), ('both eyes, estimated depth', c.apply(FE, dict(m, d=d, both=s), 'stereo'))): r.setdefault(n, []).append(score(c.grey(o), ref))
            print(f'\n{kind} | {label}: depth error px 50/75/90/95% {np.mean(err, 0).round(2)}, trusted {np.mean(bad, 0)[0]:.1%}, of those over 1 px off {np.mean(bad, 0)[1]:.1%}, trusted but hidden {np.mean(bad, 0)[2]:.2%}')
            for n, v in r.items(): v = np.mean(v, 0); print(f'  {n:28}{v[0]:6.2f} dB {v[1]:.4f}  detail {v[2]:.3f}  junk {v[3]:.3f}', flush=True)
