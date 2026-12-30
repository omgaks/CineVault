"""PRISM-08: is temporal noise reduction worth building? Host only, synthetic, no app code.

A 1080p-style scene at quarter size: textured background panning at a non-integer speed, a hard-edged
object moving the other way, a hard cut in the middle, film-like noise. Each filter only sees what a
GLES pass could: the current frame and its own previous output.
"""
import numpy as np, cv2

W, H, N, CUT = 480, 270, 64, 32
rng = np.random.default_rng(5)

def texture(seed):
    r = np.random.default_rng(seed)
    t = sum(cv2.resize(r.random((H * 2 // s, W * 3 // s)).astype(np.float32), (W * 3, H * 2), interpolation=cv2.INTER_CUBIC) * a
            for s, a in ((48, .5), (12, .3), (4, .2)))
    return (t - t.min()) / (t.max() - t.min()) * .6 + .2

SCENES = [texture(1), texture(2)]

def clean(i, speed):
    m = np.float32([[1, 0, -40 - speed * i], [0, 1, -30 - .4 * speed * i]])
    f = cv2.warpAffine(SCENES[i >= CUT], m, (W, H), flags=cv2.INTER_LINEAR)
    x = 300 - 2 * speed * (i % CUT)
    o = np.zeros((H, W), np.float32)
    cv2.circle(o, (int(x * 16), 135 * 16), 40 * 16, 1., -1, cv2.LINE_AA, 4)
    return f * (1 - o) + (.85 if i < CUT else .1) * o, o

def spatial(x, s):
    return cv2.bilateralFilter(x, 5, 3 * s, 1.5)

def run(kind, speed, noise):
    prev, out, frames = None, [], [clean(i, speed) for i in range(N)]
    for i, (f, _) in enumerate(frames):
        x = np.clip(f + rng.normal(0, noise, f.shape).astype(np.float32), 0, 1)
        if kind == "none": y = x
        elif kind == "spatial": y = spatial(x, noise)
        else:
            if prev is None: y = x
            else:
                # Local change: a small blur keeps noise itself from looking like movement.
                d = np.abs(cv2.GaussianBlur(x - prev, (5, 5), 1.2))
                if kind == "blend": w = np.full_like(x, .75)
                else: w = .8 * np.clip(1 - d / (1.6 * noise + .004), 0, 1)
                if kind == "guard+cut" or kind == "guard+cut+spatial":
                    if (d > 4 * noise + .02).mean() > .45: w[:] = 0
                y = x * (1 - w) + prev * w
            if kind == "guard+cut+spatial":
                # Where time can't help, space does.
                keep = 0 if prev is None else w / .8
                y = y * keep + spatial(x, noise) * (1 - keep)
            prev = y
        out.append(y)
    err = [(o - f) for o, (f, _) in zip(out, frames)]
    db = lambda e: 99. if (m := float(np.mean(e ** 2))) == 0 else -10 * np.log10(m)
    trail = [np.abs(cv2.GaussianBlur(e, (0, 0), 2))[(cv2.dilate(m, np.ones((25, 25))) > 0) & (m < .01)].mean()
             for i, (e, (_, m)) in enumerate(zip(err, frames)) if i % CUT > 8]
    return db(np.array(err[8:CUT])), db(err[CUT]), 1000 * float(np.mean(trail))

if __name__ == "__main__":
    print(f"{'noise':>6}{'pan px':>8}  {'filter':<20}{'dB':>7}{'dB at cut':>11}{'trail x1000':>13}")
    for noise in (.015, .04):
        for speed in (0., .37, 2.3):
            for kind in ("none", "spatial", "blend", "guard", "guard+cut", "guard+cut+spatial"):
                a, c, t = run(kind, speed, noise)
                print(f"{noise:>6}{speed:>8}  {kind:<20}{a:>7.1f}{c:>11.1f}{t:>13.2f}")
