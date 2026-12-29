"""M3 first question: how much could a second view, or an earlier frame, add at all?

The fairest test gives every method the same tool: for each small group of similar places (edge direction,
strength, coherence) the best possible linear filter is fitted on training scenes and scored on other scenes.
Only the inputs differ: this eye alone; plus the other eye, lined up with the TRUE depth; plus the previous
frame, lined up with the TRUE motion. That is a ceiling: real estimates can only do worse.
"""
import sys, cv2, numpy as np
import fixtures as fx
from bench import luma, score
from skimage import data
EH, EW = 1080, 960
CX, RY = 6, 5            # patch of this eye: 6 file columns x 5 rows
AX, AY = 4, 3            # patch of the aligned second input

def shifted(img, sx, sy=0.):
    """Per-pixel cubic lookup at (x + sx, y + sy) in file columns."""
    y, x = np.mgrid[0:img.shape[0], 0:img.shape[1]].astype(np.float32)
    return cv2.remap(img, x + np.float32(sx), y + np.float32(sy), cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE)

def patches(img, phase, cx=CX, ry=RY):
    """Columns around the output pixel; the right-hand output column sees the mirrored patch, so one filter serves both."""
    h, w = img.shape; px, py = cx // 2, ry // 2; p = np.pad(img, ((py, py), (px, px)), 'edge'); out = []
    for j in range(ry):
        for i in range(-px + 1 - 1, px):      # columns c-px .. c+px-1 for the left output column of file column c
            k = i if phase == 0 else -i
            out.append(p[j:j + h, px + k: px + k + w])
    return np.stack(out, -1)

def bucket(img):
    gx = cv2.Sobel(img, cv2.CV_32F, 1, 0, ksize=3) / 16; gy = cv2.Sobel(img, cv2.CV_32F, 0, 1, ksize=3) / 8   # columns are twice as wide
    b = lambda a: cv2.GaussianBlur(a, (5, 5), 1.); xx, yy, xy = b(gx*gx), b(gy*gy), b(gx*gy)
    disc = np.sqrt((xx - yy) ** 2 + 4*xy*xy); l1, l2 = (xx + yy + disc) / 2, np.maximum((xx + yy - disc) / 2, 0)
    ang = (.5 * np.arctan2(2*xy, xx - yy)) % np.pi; s1, s2 = np.sqrt(l1), np.sqrt(l2); coh = (s1 - s2) / (s1 + s2 + 1e-6)
    return ang, np.digitize(s1, (.0025, .008, .025)), np.digitize(coh, (.25, .5))
def bucket_id(img, phase):
    a, s, c = bucket(img); a = a if phase == 0 else (np.pi - a) % np.pi
    return (np.minimum((a / np.pi * 12).astype(int), 11) * 12 + s * 3 + c)
NB = 144
COUNT = np.zeros(NB); RIDGE = 1e-5

def train_layers(seed):
    rng = np.random.default_rng(seed); st = (fx.drawn_layers if seed % 2 else fx.film_layers)(rng)
    if seed % 2 == 0:   # never the test photographs
        st = [l for l in st if l[0].shape[0] not in (380, 290, 480)]
        p = fx.photo('rocket', 400); st.append((p, fx.disc(p.shape[1], p.shape[0], 1.5), 700, 300, 6., .8))
    return st

def material(kind, args, frames, st=None, n=12):
    st = st or fx.layers(kind); fr = [fx.render(kind, t, st) for t in range(n)]; packed = [fx.pack(l, r) for l, r, *_ in fr]
    dec = packed if args is None else fx.encode_decode(packed, args)[0]
    for t in frames:
        d, both = fr[t][2], fr[t][3]
        now, before = luma(dec[t]), luma(dec[t - 1])
        yield dict(dec=dec[t], ref=fr[t][0], y=now[:, :EW], other=now[:, EW:], prev=before[:, :EW], d=d, both=both, vel=velocity(st, fr[t], t))

def velocity(st, f, t):
    v = {round(l[4], 4): l[5] for l in st}; out = np.zeros(f[2].shape, np.float32)
    for d in np.unique(f[2]): out[f[2] == d] = v[min(v, key=lambda q: abs(q - d))]
    return out

def design(m, mode, phase, err=0.):
    y = m['y']; X = [patches(y, phase)]; col = m['d'][:, phase::2]; both = m['both'][:, phase::2]
    if mode in ('stereo', 'both'):
        a = shifted(m['other'], -(col + err) / 2); X.append(np.where(both[..., None], aligned(m['other'], -(col + err) / 2, phase), patches(y, phase, AX, AY)))
    if mode in ('time', 'both'):
        v = m['vel'][:, phase::2]; X.append(aligned(m['prev'], -v / 2, phase, -.25 * v))
    X = np.concatenate(X, -1); return X - base_mean(y)[..., None]   # brightness level removed: a filter may only add detail
def base_mean(y): return cv2.blur(y, (3, 3))
def start(y, phase): return lanczos(y)[:, phase::2]      # filters fit what plain Lanczos gets wrong
def aligned(img, sx, phase, sy=0.):
    out = []
    for j in (-1, 0, 1):
        for i in range(-2, 2): out.append(shifted(img, sx + (i if phase == 0 else -i), np.float32(sy) + j))
    return np.stack(out, -1)

def fit(mats, mode, err=0.):
    A = B = None; COUNT[:] = 0
    for m in mats:
        r = luma(fx.to8(m['ref']))
        for ph in (0, 1):
            X = design(m, mode, ph, err).reshape(EH * EW, -1); t = (r[:, ph::2] - start(m['y'], ph)).ravel(); b = bucket_id(m['y'], ph).ravel()
            if A is None: k = X.shape[1]; A = np.zeros((NB, k, k)); B = np.zeros((NB, k))
            o = np.argsort(b, kind='stable'); X, t, b = X[o], t[o], b[o]; edges = np.searchsorted(b, np.arange(NB + 1))
            COUNT[:] += np.diff(edges)
            for q in range(NB):
                x = X[edges[q]:edges[q + 1]].astype(np.float64); A[q] += x.T @ x; B[q] += x.T @ t[edges[q]:edges[q + 1]]
    total = A.sum(0), B.sum(0); k = A.shape[1]; out = []
    for q in range(NB):   # rare groups lean on the average filter
        lean = 2e4 / COUNT[q] if COUNT[q] else 1.; w = lean * COUNT[q] / COUNT.sum() if COUNT[q] else 1.
        a = A[q] + total[0] * w + np.eye(k) * RIDGE * max(COUNT[q], 2e4); out.append(np.linalg.solve(a, B[q] + total[1] * w))
    return np.float32(out)
def apply(F, m, mode, err=0.):
    o = np.zeros((EH, EW * 2), np.float32)
    for ph in (0, 1): o[:, ph::2] = start(m['y'], ph) + np.einsum('hwk,hwk->hw', design(m, mode, ph, err), F[bucket_id(m['y'], ph)])
    return np.clip(o, 0, 1)

def lanczos(y): return cv2.resize(y, (EW * 2, EH), interpolation=cv2.INTER_LANCZOS4)
def grey(a): return np.repeat(fx.to8(a)[..., None], 3, 2)

if __name__ == '__main__':
    for label, args in ((('uncompressed', None), ('2.1 Mbps', ['-b:v', '2120k']), ('8 Mbps', ['-b:v', '8M'])))[:int(sys.argv[1]) if len(sys.argv) > 1 else 3]:
        tr = [m for s in (100, 101, 102, 103) for m in material('film', args, (5, 10), train_layers(s))]
        F = {k: fit(tr, k) for k in ('one eye', 'stereo', 'time', 'both')}
        for kind in ('film', 'drawn'):
            te = list(material(kind, args, (6, 9))); print(f'\n{kind} | {label}  (brightness only)   dB   SSIM  detail  junk  halo')
            sc = lambda f: np.mean([score(grey(f(m)), grey(luma(fx.to8(m['ref'])))) for m in te], 0)
            rows = {'Lanczos': lambda m: lanczos(m['y'])}
            for k, f in F.items(): rows['fitted: ' + k] = lambda m, k=k, f=f: apply(f, m, k)
            rows['fitted: stereo, depth 0.5 px off'] = lambda m: apply(F['stereo'], m, 'stereo', .5)
            rows['fitted: stereo, depth 1 px off'] = lambda m: apply(F['stereo'], m, 'stereo', 1.)
            for n, f in rows.items(): r = sc(f); print(f'  {n:34}{r[0]:6.2f} {r[1]:.4f} {r[2]:6.3f} {r[3]:6.3f} {r[4]:5.2f}', flush=True)
        np.save(f'/tmp/F_{label.split()[0]}.npy', F['one eye'])
