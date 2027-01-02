"""Fits CineVault's own filters for Half side-by-side films and writes them into HalfSbsTable.kt.

Not a neural network and nobody's weights. BALANCED: how strongly the brightness changes and in which direction gives a
place on a 5 x 5 map (four maps, by strength). Every point of the map holds how much of three fixed filters to add to
plain Catmull-Rom; between points it is blended, so nothing jumps. LITE: one fixed six-column filter.
Both come from one least-squares problem, so rerunning gives the same numbers. They learn from six freely licensed
textures (fixtures.TEXTURES); the test photographs and test scenes are never used.   Usage: python3 fit.py
"""
import ctypes, pathlib, re, subprocess, base64, numpy as np
import fixtures as fx
HERE = pathlib.Path(__file__).resolve().parent; EW, D, NODES = 960, 18, 100
STEP = np.float32([6e-6, 4e-5, 2e-4, 1e-3]); CUBIC = np.array([-.0234375, .2265625, .8671875, -.0703125])
USED = [1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 13, 14, 15, 16]      # a plus: four columns above and below, six in the row itself
RATES = {'clean': None, '8M': ['-b:v', '8M'], '4M': ['-b:v', '4M'], '2M': ['-b:v', '2120k']}
luma = lambda a: a.astype(np.float32) @ np.float32([.2126, .7152, .0722]) / 255
_lib = None
def lib():
    global _lib
    if _lib is None:
        subprocess.run(['gcc', '-O3', '-march=native', '-ffast-math', '-fopenmp', '-shared', '-fPIC', str(HERE / 'fit.c'), '-o', '/tmp/fit.so', '-lm'], check=True); _lib = ctypes.CDLL('/tmp/fit.so')
    return _lib
ptr = lambda a: a.ctypes.data_as(ctypes.c_void_p)
f32 = lambda a: np.ascontiguousarray(a, np.float32)

def sums(data, every=3):
    c = 4 * D; A, B, N, A1, B1 = np.zeros((NODES, c, c)), np.zeros((NODES, c)), np.zeros(NODES), np.zeros((D, D)), np.zeros(D)
    for y, ref in data:
        for s in (1, -1):    # upside down as well: up and down must not matter
            a, b = f32(y[::s]), f32(ref[::s]); lib().sums(ptr(a), ptr(b), *a.shape, ptr(STEP), every, ptr(A), ptr(B), ptr(N), ptr(A1), ptr(B1))
    n = NODES * D; M, V, off = np.zeros((n, n)), np.zeros(n), (0, 1, 5, 6)
    for q in np.nonzero(N)[0]:
        for i in range(4):
            I = (q + off[i]) * D; V[I:I + D] += B[q, i * D:(i + 1) * D]
            for j in range(4): J = (q + off[j]) * D; M[I:I + D, J:J + D] += A[q, i * D:(i + 1) * D, j * D:(j + 1) * D]
    return M, V, N.sum(), A1, B1
def balanced(M, V, total, k=3, rounds=12):
    """Full weights for every map point first, then the three filters and their amounts that lose least against the truth."""
    m = len(USED); I = np.concatenate([np.array(USED) + i * D for i in range(NODES)]); M, V = M[np.ix_(I, I)], V[I]; P = sum(M[i*m:(i+1)*m, i*m:(i+1)*m] for i in range(NODES)) / total; b = V.reshape(NODES, m).sum(0) / total
    for i in range(NODES): J = slice(i * m, (i + 1) * m); M[J, J] += P * 1.3e4 + np.eye(m) * .13; V[J] += b * 1.3e4     # hardly used points lean on the average
    W = np.linalg.solve(M, V).reshape(NODES, m); M4, V2 = M.reshape(NODES, m, NODES, m), V.reshape(NODES, m)
    w = np.sqrt([np.trace(M4[i, :, i]) for i in range(NODES)])[:, None]; F = np.linalg.svd(W * w, full_matrices=False)[2][:k]
    for _ in range(rounds):
        Q = np.einsum('kijb,lb->ikjl', np.einsum('ka,iajb->kijb', F, M4, optimize=True), F, optimize=True).reshape(NODES * k, -1); C = np.linalg.solve(Q + np.eye(len(Q)) * 1e-9 * np.trace(Q) / len(Q), (V2 @ F.T).ravel()).reshape(NODES, k)
        Q = np.einsum('kajb,jl->kalb', np.einsum('ik,iajb->kajb', C, M4, optimize=True), C, optimize=True).reshape(k * m, -1); F = np.linalg.solve(Q + np.eye(len(Q)) * 1e-9 * np.trace(Q) / len(Q), (C.T @ V2).ravel()).reshape(k, m)
        q, r = np.linalg.qr(F.T); F, C = q.T, C @ r.T
    out = np.zeros((k, D)); out[:, USED] = F; return C, out
def lite(A1, B1):
    row = list(range(6, 12)); f = np.linalg.solve(A1[np.ix_(row, row)], B1[row]); w = f.copy(); w[1:5] += CUBIC * (1 - f.sum()); return w     # columns -3..2, sums to 1
def rebuild(y, W):
    y, W = f32(y), f32(W); o = np.empty((y.shape[0], 2 * y.shape[1]), np.float32); lib().rebuild(ptr(y), *y.shape, ptr(STEP), ptr(W), ptr(o)); return o
def stored(C, F):
    s = np.abs(C).max(0); q = np.clip(np.round(C / s * 127), -127, 127); return q.astype(int), s

def write_kotlin(q, s, F, w):
    n = lambda v: f'{v:.6f}'; v4 = lambda a: 'vec4(' + ', '.join(map(n, a)) + ')'; k = lambda f: f'dot(a, {v4(f[1:5])}) + dot(b, {v4(f[13:17])}) + dot(f, {v4(f[6:10])}) + dot(n, vec2({n(f[10])}, {n(f[11])}))'
    rgba = np.concatenate([q + 128, np.full((NODES, 1), 128)], 1).astype(np.uint8); b = base64.b64encode(rgba.tobytes()).decode(); lines = lambda parts, tail='': ' +\n'.join(f'        "{p}"' for p in parts)
    (HERE.parents[1] / 'app/src/main/java/com/sole/cinevault/picture/stereo/HalfSbsTable.kt').write_text(f'''package com.sole.cinevault.picture.stereo

/**
 * CineVault's own numbers, written by tools/stereovision/fit.py: don't edit. Least squares, not a neural network
 * and nobody's model. They learned from six textures that are CC0 or NASA public domain (named in fixtures.py);
 * none of their pixels are stored here.
 *
 * [BASE64] is a {5} x {20} RGBA map, one byte each, 128 is zero: how much of each fixed filter a kind of edge needs.
 */
internal object HalfSbsTable {{
    const val GRID = 5
    const val SLICES = 4
    /** Strength of the change in brightness, times 256, where the next map starts. Below the first nothing is added. */
''' + ''.join(f'    const val STEP{i} = "{t * 256:.6f}"\n' for i, t in enumerate(STEP)) + f'''    const val SCALE = "vec3({', '.join(n(x / 127) for x in s)})"
    /** The three filters: the row above, the row below, the row itself (six columns). */
    const val FILTERS =
{lines([k(F[0]) + ', ', k(F[1]) + ', ', k(F[2])])}
    /** Six columns, far to near. Sums to one. */
    const val LITE =
        "film(-3.0) * {n(w[0])} + a * {n(w[1])} + b * {n(w[2])} + c * {n(w[3])} + d * {n(w[4])} + film(2.0) * {n(w[5])}"
    const val BASE64 =
{lines([b[i:i + 100] for i in range(0, len(b), 100)])}
}}
''')
def training():
    for args in RATES.values():
        for k, soft in enumerate((.3, .45, .6, .7, .8, 1., 1.3)):
            st = fx.texture_layers(900 + k, soft); fr = [fx.render('film', t, st) for t in range(8)]; packed = [fx.pack(l, r) for l, r, *_ in fr]
            yield luma((packed if args is None else fx.encode_decode(packed, args)[0])[6][:, :EW]), luma(fx.to8(fr[6][0]))
if __name__ == '__main__':
    M, V, total, A1, B1 = sums(training()); C, F = balanced(M, V, total); q, s = stored(C, F); w = lite(A1, B1); write_kotlin(q, s, F, w); np.savez('/tmp/filters.npz', W=(q * s / 127) @ F, lite=w); print('scales', s.round(4), 'lite', w.round(4), w.sum())
