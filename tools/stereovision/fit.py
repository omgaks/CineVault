"""M2: fits CineVault's own column-rebuilding table for Half side-by-side films, and exports it.

Not a neural network and nobody's weights: for each of a few dozen kinds of place (edge direction, strength,
coherence) this solves one least-squares problem and stores the resulting small filter. Rerunning it gives the same
numbers. It learns from six freely licensed textures (fixtures.TEXTURES); the test photographs and test scenes are never used.
The first table learned from drawn shapes and noise only (`scenes`); real textures nearly doubled the gain on photographs.
"""
import sys, cv2, numpy as np
import fixtures as fx
from bench import luma
EH, EW = 1080, 960
ANGLES, STRENGTH, COHERENCE = 12, (.0025, .008, .025), (.25, .5)
NB = ANGLES * (len(STRENGTH) + 1) * (len(COHERENCE) + 1)
K = {'full': (6, 5), 'mid': (4, 5), 'small': (4, 3)}

def patch(y, phase, cx, ry):
    """[..., ry, cx]. Column order runs from far left to far right for the left output column, mirrored for the right one."""
    h, w = y.shape; a, b = cx // 2, ry // 2; p = np.pad(y, ((b, b), (a, a)), 'edge'); q = np.empty((h, w, ry, cx), np.float32)
    for j in range(ry):
        for i in range(cx):
            k = (i - a) if phase == 0 else (a - i); q[:, :, j, i] = p[j:j + h, a + k:a + k + w]
    return q
def cubic(phase_patch):
    """Catmull-Rom a quarter column towards the nearer side: what the app does today, without its limiter. Patch columns -2..1 around the pixel."""
    cx, ry = phase_patch.shape[-1], phase_patch.shape[-2]; r = phase_patch[..., ry // 2, :]; m = cx // 2; f = .75
    a, b, c, d = r[..., m - 2], r[..., m - 1], r[..., m], r[..., m + 1]
    return b + .5 * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)))
def kind_of_place(p):
    """From the patch alone, so the shader needs no extra reads. Mirrored patches give mirrored angles by themselves."""
    cx, ry = p.shape[-1], p.shape[-2]; m, n = cx // 2, ry // 2; xx = yy = xy = 0
    for j in range(max(1, n - 1), min(ry - 1, n + 2)) if ry >= 5 else (1,):
        for i in range(m - 1, m + 2):
            if i + 1 >= cx or i < 1: continue
            gx = (p[..., j, i + 1] - p[..., j, i - 1]) * .25; gy = (p[..., j + 1, i] - p[..., j - 1, i]) * .5   # a file column is two pixels wide
            w = (2. if j == n else 1.) * (2. if i == m else 1.); xx = xx + w * gx * gx; yy = yy + w * gy * gy; xy = xy + w * gx * gy
    s = 16. if ry >= 5 else 4.; xx, yy, xy = xx / s, yy / s, xy / s
    disc = np.sqrt((xx - yy) ** 2 + 4 * xy * xy); l1, l2 = np.sqrt((xx + yy + disc) / 2), np.sqrt(np.maximum((xx + yy - disc) / 2, 0))
    ang = np.minimum((.5 * np.arctan2(2 * xy, xx - yy) / np.pi * ANGLES + .01) % ANGLES, ANGLES - 1).astype(int)   # the nudge: level and upright edges always fall in the same group
    return ang * 12 + np.digitize(l1, STRENGTH) * 3 + np.digitize((l1 - l2) / (l1 + l2 + 1e-6), COHERENCE)

def scenes(seed):
    """Generated only: rock-like and foliage-like textures, drawn shapes, lettering, wires. No photographs."""
    rng = np.random.default_rng(seed); st = fx.drawn_layers(rng) if seed % 2 else [l for l in fx.film_layers(rng) if l[0].shape[0] not in (380, 290, 480)]
    for k in range(3):   # lettering-like strokes and curved hair-like lines
        ink = np.zeros((420, 700), np.uint8)
        if (seed + k) % 2:
            for r in range(5): cv2.putText(ink, ''.join(chr(rng.integers(48, 123)) for _ in range(18)), (10, 60 + 80 * r), int(rng.choice([0, 2, 3, 4, 6])), float(rng.uniform(.6, 1.8)), 255, int(rng.integers(1, 4)), cv2.LINE_AA)
        else:
            for _ in range(60): c = rng.uniform(0, [700, 420], (4, 2)); t = np.linspace(0, 1, 40)[:, None]; b = (1-t)**3*c[0] + 3*(1-t)**2*t*c[1] + 3*(1-t)*t*t*c[2] + t**3*c[3]; cv2.polylines(ink, [np.int32(b * 16)], False, int(rng.integers(100, 256)), int(rng.integers(1, 3)), cv2.LINE_AA, 4)
        ink = ink.astype(np.float32) / 255; col = np.ones((420, 700, 3), np.float32) * rng.uniform(0, 1, 3).astype(np.float32); st.append((col, ink, int(rng.integers(0, 1200)), int(rng.integers(0, 640)), float(rng.uniform(-6, 14)), float(rng.uniform(-1.5, 1.5))))
    return st
def pairs(seed, args, pick=(5, 10), n=12):
    st = scenes(seed); fr = [fx.render('film', t, st) for t in range(n)]; packed = [fx.pack(l, r) for l, r, *_ in fr]
    dec = packed if args is None else fx.encode_decode(packed, args)[0]
    for t in pick:
        for e in (0, 1): yield luma(dec[t][:, e * EW:(e + 1) * EW]), luma(fx.to8(fr[t][e]))

def solve(data, size):
    cx, ry = K[size]; k = cx * ry; A, B, N = np.zeros((NB, k, k)), np.zeros((NB, k)), np.zeros(NB)
    for y, ref in data:
        for ph in (0, 1):
            p = patch(y, ph, cx, ry); c = cubic(p); b = kind_of_place(p).ravel(); t = (ref[:, ph::2] - c).ravel(); X = (p - c[..., None, None]).reshape(-1, k)
            o = np.argsort(b, kind='stable'); X, t = X[o], t[o]; e = np.searchsorted(b[o], np.arange(NB + 1)); N += np.diff(e)
            for q in np.nonzero(np.diff(e))[0]: x = X[e[q]:e[q + 1]].astype(np.float64); A[q] += x.T @ x; B[q] += x.T @ t[e[q]:e[q + 1]]
    TA, TB = A.sum(0) / N.sum(), B.sum(0) / N.sum(); out = []
    for q in range(NB): out.append(np.linalg.solve(A[q] + TA * 2e4 + np.eye(k) * 1e-5 * max(N[q], 2e4), B[q] + TB * 2e4))
    return np.float32(out)
def rebuild(y, F, size, limit=True):
    cx, ry = K[size]; o = np.zeros((y.shape[0], y.shape[1] * 2), np.float32)
    for ph in (0, 1):
        p = patch(y, ph, cx, ry); c = cubic(p); v = c + np.einsum('hwk,hwk->hw', (p - c[..., None, None]).reshape(*y.shape, -1), F[kind_of_place(p)])
        if limit:   # may pass the neighbourhood's range a little (that is where lost contrast lives), never far
            m, n = cx // 2, ry // 2; q = p[..., n - 1:n + 2, m - 1:m + 1]; l, h = q.min((-1, -2)), q.max((-1, -2)); s = .15 * (h - l); v = np.clip(v, l - s, h + s)
        o[:, ph::2] = v
    return np.clip(o, 0, 1)
RATES = {'clean': None, '8M': ['-b:v', '8M'], '4M': ['-b:v', '4M'], '2M': ['-b:v', '2120k']}

# ---- export: 144 filters x 20 numbers, one signed byte each (128 is zero), 5 RGBA texels per row ----
def quantise(F):
    s = float(np.abs(F).max()); return np.clip(np.round(F / s * 127), -127, 127).astype(int), s
def write_kotlin(q, s):
    import base64, re, pathlib
    f = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/java/com/sole/cinevault/picture/stereo/HalfSbsTable.kt'; t = f.read_text()
    b = base64.b64encode((q.reshape(-1) + 128).astype(np.uint8).tobytes()).decode(); parts = [b[i:i + 128] for i in range(0, len(b), 128)]
    t = re.sub(r'SCALE = [\d.]+f', f'SCALE = {s:.6f}f', t); i = t.index('const val BASE64 =') + len('const val BASE64 =')
    f.write_text(t[:i] + '\n' + ' +\n'.join(f'        "{p}"' for p in parts) + '\n}\n')
if __name__ == '__main__':
    def data():
        for args in RATES.values():
            for k, soft in enumerate((.3, .45, .6, .7, .8, 1., 1.3)):
                st = fx.texture_layers(900 + k, soft); fr = [fx.render('film', t, st) for t in range(8)]; packed = [fx.pack(l, r) for l, r, *_ in fr]
                yield luma((packed if args is None else fx.encode_decode(packed, args)[0])[6][:, :EW]), luma(fx.to8(fr[6][0]))
    F = solve(data(), 'mid')
    q, s = quantise(F); assert np.abs(F - q * s / 127).max() < s / 250
    np.savez('/tmp/table.npz' if len(sys.argv) < 2 else sys.argv[1], q=q, scale=s); write_kotlin(q, s); print('scale', s, 'largest', np.abs(F).max(), 'numbers', q.size)
