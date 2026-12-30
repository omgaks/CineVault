"""What half precision (as phone GPUs use for mediump) does to each tier: the same steps in float32 and float16. Usage: python3 precision.py"""
import re, numpy as np, fixtures as fx, shaders as sh
num = lambda t: [float(x) for x in re.findall(r'-?\d+\.\d+', t)]; src = (sh.PIC / sh.NUMBERS).read_text(); part = lambda k: ''.join(re.findall(r'"(.*?)"', re.search(r'const val ' + k + r' =(.*?)(?=\n    (?:const|/\*\*))', src, re.S).group(1)))
FILT, SCALE, STEPS, LITE = np.array(num(part('FILTERS'))).reshape(3, 14), num(part('SCALE')), [num(part(f'STEP{i}'))[0] for i in range(4)], [v for i, v in enumerate(num(part('LITE'))) if i not in (0, 6)]
MAP = sh.extra()['uMap'][..., :3].astype(np.float32); LUM = (.2126, .7152, .0722)
def total(t, terms):
    s = None
    for w, v in terms: x = t(w) * v; s = x if s is None else (s + x).astype(t)
    return s
def run(eye, tier, t):
    """eye: h x w x 3 uint8, one eye. t: the float type of everything the shader calls mediump."""
    f = (eye / 255).astype(t); h, w = f.shape[:2]; out = np.empty((h, 2 * w, 3), np.uint8); c = np.arange(w); at = lambda a, i, j, way: a[np.clip(np.arange(h) + j, 0, h - 1)[:, None], np.clip(c + way * i, 0, w - 1)[None]]
    y8 = np.round(total(t, [(l, f[..., k]) for k, l in enumerate(LUM)]).astype(np.float64) * 255) / 255; Y = y8.astype(t)
    for side, way in ((0, 1), (1, -1)):
        if tier == 'LITE':
            p = [at(f, i, 0, way) for i in range(-3, 3)]; v = total(t, list(zip(LITE, p))); lo, hi = np.minimum(p[2], p[3]), np.maximum(p[2], p[3]); s = t(.15) * (np.maximum(hi, np.maximum(p[1], p[4])) - np.minimum(lo, np.minimum(p[1], p[4]))); r = np.clip(v, lo - s, hi + s)
        else:
            m, a, b = [at(Y, i, 0, way) for i in range(-3, 3)], [at(Y, i, -1, way) for i in range(-2, 2)], [at(Y, i, 1, way) for i in range(-2, 2)]
            plain = total(t, list(zip((-.0234375, .2265625, .8671875, -.0703125), m[1:5]))); ac = [(m[i + 1] - m[i - 1]) * t(4) for i in (2, 3)]; dn = [(b[i - 1] - a[i - 1]) * t(8) for i in (2, 3)]; sh_ = (1 / 3, 2 / 3)
            xx, yy, xy = (total(t, [(sh_[k], g[k] * q[k]) for k in (0, 1)]) for g, q in ((ac, ac), (dn, dn), (ac, dn))); e = xx + yy; on = e >= t(STEPS[0]); sl = sum((e >= t(s)).astype(int) for s in STEPS[1:]); d = np.where(on, e, t(1))
            u, q = np.clip(((xx - yy) / d).astype(np.float32) * 2 + 2, 0, 4), np.clip((t(2) * xy / d).astype(np.float32) * 2 + 2, 0, 4); i, j = np.minimum(u.astype(int), 3), np.minimum(q.astype(int), 3); u, q = (u - i)[..., None], (q - j)[..., None]; M = lambda x, y: MAP[sl * 5 + j + y, i + x]
            need = (((M(0, 0) * (1 - u) + M(1, 0) * u) * (1 - q) + (M(0, 1) * (1 - u) + M(1, 1) * u) * q) / 255).astype(t); need = [((need[..., k] * t(255)).astype(t) - t(128)) * t(SCALE[k]) for k in range(3)]
            taps = [x - plain for x in a + b + m]; v = plain + np.where(on, total(t, [(1, n * total(t, list(zip(FILT[k], taps)))) for k, n in enumerate(need)]), t(0)); near = [a[1], a[2], b[1], b[2], m[2], m[3]]; lo, hi = np.minimum.reduce(near), np.maximum.reduce(near); s = t(.15) * (hi - lo); v = np.clip(v, lo - s, hi + s)
            g, n = t(.25) / (np.abs(m[2] - v) + t(.02)), t(.75) / (np.abs(m[3] - v) + t(.02)); k = (n / (g + n))[..., None]; col = at(f, -1, 0, way) * (t(1) - k) + at(f, 0, 0, way) * k; r = col + v[..., None] - total(t, [(l, col[..., z]) for z, l in enumerate(LUM)])[..., None]
        out[:, side::2] = np.round(np.clip(r.astype(np.float64), 0, 1) * 255)
    return out
if __name__ == '__main__':
    for kind in ('photos', 'film', 'unseen', 'dark'):
        eye = fx.pack(*fx.render(kind, 5)[:2])[:, :960]
        for tier in ('BALANCED', 'LITE'):
            a, b = run(eye, tier, np.float32), run(eye, tier, np.float16); d = np.abs(a.astype(int) - b).max(2); print(f'{kind:7} {tier:9} half against full precision: mean {d.mean():.3f}, 99.5% {int(np.percentile(d, 99.5))}, largest {d.max()} of 255; over 2 steps: {(d > 2).mean():.4%}')
