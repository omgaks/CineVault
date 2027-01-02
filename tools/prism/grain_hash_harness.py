"""PRISM-05 F5: compares grain hashes on the host in 32-bit float. Synthetic; not a device measurement.

Usage: python3 grain_hash_harness.py
"grain" rows are the triangular sum the shader really adds (std .408). "sin (GPU)" adds the 2^-11 absolute error that the Vulkan precision table allows for sin(), the
error class behind the banding reports on some mobile GPUs. "perm" is exact in 32-bit float:
every intermediate value is a whole number below 2^24, so every GPU gives the same grain.
"""
import numpy as np
F = np.float32
fract = lambda v: v - np.floor(v)

def sin_hash(x, y, err=0.0):
    a = F(x * F(12.9898) + y * F(78.233))
    s = np.sin(a).astype(F)
    if err: s = (np.round(s / F(err)) * F(err)).astype(F)
    return fract(F(s * F(43758.5453)))

def perm(v, a, m):  # permutation polynomial (a*v+1)*v mod m
    v = F(F(F(a) * v + F(1)) * v)
    assert v.max() < 2 ** 24
    r = F(v - F(np.floor(v / F(m)) * F(m)))
    # A GPU division may round a quotient to the next whole number; the remainder then lands one
    # period out. Put it back, as the shader does.
    return F(np.where(r < 0, r + F(m), np.where(r >= F(m), r - F(m), r)))

def perm_hash(x, y, s):
    x, y = np.floor(x).astype(F), np.floor(y).astype(F)
    m = lambda v, n: F(v - np.floor(v / F(n)) * F(n))
    p = perm(m(perm(m(perm(m(x, 529), 46, 529) + m(y, 529), 529), 46, 529) + F(s), 529), 46, 529)
    q = perm(m(perm(m(perm(m(x, 361), 38, 361) + m(y, 361), 361), 38, 361) + F(m(F(s), 361)), 361), 38, 361)
    return F((p + F(.5)) / F(529)), F((q + F(.5)) / F(361))

W, H = 1920, 1080
X, Y = np.meshgrid(np.arange(W, dtype=F) + F(.5), np.arange(H, dtype=F) + F(.5))

def frame(kind, t):
    ms = (t * 1000 // 24) % 997; seed = F(ms / 997)
    if kind.startswith('perm'):
        p, q = perm_hash(X, Y, ms % 529)
        if kind == 'perm sum': return p + q  # rejected: each part repeats every 529 / 361 pixels
        v = F(F(2) * fract(F(p + q)) - F(1))
        return F(np.sign(v) * (F(1) - np.sqrt(F(1) - np.abs(v)))) if kind == 'perm grain' else fract(p + q)
    nx, ny = F(X + seed * F(113)), F(Y + seed * F(71))
    err = 2 ** -11 if 'GPU' in kind else 0
    one = sin_hash(nx, ny, err)
    return one + sin_hash(F(nx * F(1.37) + F(17)), F(ny * F(1.37) + F(17)), err) if 'grain' in kind else one

def spike(n):  # strongest repeating pattern relative to white noise of the same size
    f = np.abs(np.fft.rfft2(n[:1024, :1024] - n[:1024, :1024].mean())) ** 2
    return f.max() / f.mean()

def stats(kind):
    a, b = frame(kind, 0), frame(kind, 1)
    c = a - a.mean()
    cor = lambda u, v: float((u * v).mean() / a.var())
    d = b - b.mean()
    # does the next frame look like this one slid sideways? (crawling grain)
    fa, fb = np.fft.rfft2(c[:1024, :1024]), np.fft.rfft2(d[:1024, :1024])
    slide = np.fft.irfft2(fa * np.conj(fb)).max() / (1024 * 1024 * a.var())
    return a.mean(), a.std(), cor(c[:, 1:], c[:, :-1]), cor(c[1:], c[:-1]), spike(a), slide, len(np.unique(a))

if __name__ == '__main__':
    print(f"{'hash':14} mean   std        corrX    corrY    spike(white~14) slide  levels")
    for k in ('sin', 'sin (GPU)', 'perm', 'sin grain', 'sin GPU grain', 'perm sum', 'perm grain'):
        m, s, cx, cy, sp, sl, lv = stats(k)
        print(f"{k:14} {m:.4f} {s:.4f}     {cx:+.4f}  {cy:+.4f}  {sp:9.1f}       {sl:.3f}  {lv}")
