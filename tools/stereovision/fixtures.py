"""StereoVision fixtures: synthetic stereo films whose sharp picture and depth are known.

Every scene is a stack of textured layers. Each layer has its own disparity (depth) and speed, so
the true left and right eye, the true shift per pixel and the hidden (occluded) areas are all exact.
Textures come from a seeded generator plus four free photographs that ship with scikit-image
(astronaut: NASA, public domain; coffee, chelsea, rocket: CC0). No film content.
"""
import subprocess, tempfile, pathlib, cv2, numpy as np
from skimage import data

W, H, FPS = 1920, 1080, 24
SEED = 27

def fractal(rng, w, h, power=1.1):
    f = np.fft.rfft2(rng.standard_normal((h, w)))
    r = np.hypot(np.fft.fftfreq(h)[:, None], np.fft.rfftfreq(w)[None]); r[0, 0] = 1
    a = np.fft.irfft2(f * r ** -power * (r < .42), (h, w)); a -= a.mean()
    return (a / a.std()).astype(np.float32)

def tint(a, base, gain):
    return np.clip(np.float32(base) + a[..., None] * np.float32(gain), 0, 1)

def disc(w, h, soft=1.2):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    r = np.hypot((x - w / 2) / (w / 2 - 3), (y - h / 2) / (h / 2 - 3))
    return np.clip((1 - r) * min(w, h) / 2 / soft + .5, 0, 1)

def photo(name, size):
    a = getattr(data, name)()[..., :3].astype(np.float32) / 255
    s = size / min(a.shape[:2]); assert s <= 1
    return cv2.resize(a, None, fx=s, fy=s, interpolation=cv2.INTER_AREA)

def film_layers(rng):
    """Texture-rich 'live action': rock, foliage-like clumps, photographs, skin-toned shape, fine wires."""
    back = tint(fractal(rng, W + 400, H + 120, 1.35), (.42, .47, .50), (.10, .10, .12))
    mid = tint(fractal(rng, 1300, 700, .95), (.30, .38, .22), (.11, .12, .07))
    edge = fractal(rng, 1300, 700, 1.8); mid_a = np.clip((edge + .3) * 14, 0, 1) * disc(1300, 700, 30)
    out = [(back, None, -200, -60, -9., .6), (mid, mid_a, 420, 300, -2., -1.3)]
    for name, size, x, y, d, v in (('coffee', 380, 140, 90, 3.25, .9), ('chelsea', 290, 1330, 110, 7.5, -.7), ('astronaut', 480, 760, 420, 12., .4)):
        p = photo(name, size); out.append((p, disc(p.shape[1], p.shape[0], 1.5), x, y, d, v))
    skin = tint(fractal(rng, 420, 420, 1.5), (.74, .53, .42), (.035, .03, .03)); out.append((skin, disc(420, 420), 230, 560, 5.5, 1.7))
    wires = np.zeros((900, 500), np.float32)
    for k in range(7): cv2.line(wires, (k * 60 + 20, 0), (k * 38 + 160, 899), 1., 1 + k % 3, cv2.LINE_AA)
    out.append((np.full((900, 500, 3), .07, np.float32), wires, 1330, 90, 15.4, -.5)); return out

def drawn_layers(rng):
    """Drawn animation: flat paint, gradients, outlines of 1 to 4 px, cross-hatching, half-tone dots."""
    y, x = np.mgrid[0:H + 120, 0:W + 400].astype(np.float32)
    sky = np.stack([.35 + .3 * y / H, .55 + .22 * y / H, .85 - .1 * y / H], -1); out = [(np.clip(sky, 0, 1), None, -200, -60, -8., .5)]
    for i in range(9):
        w, h = int(rng.integers(220, 560)), int(rng.integers(220, 560))
        base = rng.uniform(.25, .95, 3).astype(np.float32); a = disc(w, h)
        c = np.ones((h, w, 3), np.float32) * base; yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        ink = np.zeros((h, w), np.float32); t = 1 + i % 4
        cv2.ellipse(ink, (w // 2, h // 2), (w // 2 - 8, h // 2 - 8), 0, 0, 360, 1., t, cv2.LINE_AA)
        for k in range(6): cv2.ellipse(ink, (w // 2, h // 2 + 10 * k), (w // 3, h // 5), 20 * i, 180, 330, 1., t, cv2.LINE_AA)
        if i % 3 == 1: ink = np.maximum(ink, np.clip(np.cos((xx * .8 + yy * .6) * 2 * np.pi / 7) * 3 - 1.6, 0, 1) * (yy > h * .6))
        if i % 3 == 2: ink = np.maximum(ink, .6 * np.clip((np.cos(xx * 2 * np.pi / 8) + np.cos(yy * 2 * np.pi / 8)) * 2 - 1.6, 0, 1) * (yy < h * .4))
        c = c * (1 - .15 * (xx > w * .55))[..., None]
        out.append((c * (1 - ink[..., None]) + .06 * ink[..., None], a, int(rng.integers(20, W - 500)), int(rng.integers(20, H - 460)),
                    float(rng.uniform(-6, 16)), float(rng.uniform(-1.8, 1.8))))
    return sorted(out, key=lambda l: l[4])

def drawn_unseen_layers():
    """Drawn animation with shapes, spacings and angles the table was never fitted on: speed lines, polygons, brush strokes, other hatching and dots."""
    rng = np.random.default_rng(SEED + 1000); y, x = np.mgrid[0:H + 120, 0:W + 400].astype(np.float32)
    sky = np.stack([.9 - .2 * y / H, .6 - .1 * y / H, .45 + .2 * x / W], -1); out = [(np.clip(sky, 0, 1), None, -200, -60, -8., .5)]
    for i in range(9):
        w, h = int(rng.integers(260, 600)), int(rng.integers(260, 560)); yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        a, ink = np.zeros((h, w), np.float32), np.zeros((h, w), np.float32); n = 3 + i % 5; turn = rng.uniform(0, 6.28)
        pts = np.stack([w / 2 + (w / 2 - 6) * np.cos(turn + np.arange(n) * 2 * np.pi / n), h / 2 + (h / 2 - 6) * np.sin(turn + np.arange(n) * 2 * np.pi / n)], -1)
        cv2.fillPoly(a, [np.int32(pts * 16)], 1., cv2.LINE_AA, 4); cv2.polylines(ink, [np.int32(pts * 16)], True, 1., 2 + i % 3, cv2.LINE_AA, 4)
        for _ in range(14):   # brush strokes that grow and shrink
            c = rng.uniform(0, [w, h], (3, 2)); t = np.linspace(0, 1, 60)[:, None]; b = (1 - t) ** 2 * c[0] + 2 * t * (1 - t) * c[1] + t * t * c[2]
            for (px, py), r in zip(b, 2.2 * np.sin(np.pi * t[:, 0])): cv2.circle(ink, (int(px * 16), int(py * 16)), int(r * 16), 1., -1, cv2.LINE_AA, 4)
        if i % 3 == 0: ink = np.maximum(ink, np.clip(np.cos(np.arctan2(yy - h * .5, xx - w * .2) * 110) * 3 - 1.8, 0, 1) * (np.hypot(yy - h * .5, xx - w * .2) > 150))
        if i % 3 == 1: th, per = rng.uniform(0, np.pi), rng.uniform(5, 13); ink = np.maximum(ink, np.clip(np.cos((xx * np.cos(th) + yy * np.sin(th)) * 2 * np.pi / per) * 3 - 1.6, 0, 1) * (xx < w * .5))
        if i % 3 == 2: per = rng.uniform(5.5, 12); ink = np.maximum(ink, np.clip((np.cos((xx + yy) * 4.44 / per) + np.cos((xx - yy) * 4.44 / per)) * 2 - 1.4, 0, 1) * (yy > h * .5))
        c = np.ones((h, w, 3), np.float32) * rng.uniform(.2, .95, 3).astype(np.float32)
        out.append((c * (1 - ink[..., None]) + .05 * ink[..., None], a, int(rng.integers(0, W - 500)), int(rng.integers(0, H - 460)), float(rng.uniform(-6, 16)), float(rng.uniform(-1.8, 1.8))))
    return sorted(out, key=lambda l: l[4])

TEXTURES = ('camera', 'brick', 'grass', 'gravel', 'hubble_deep_field', 'retina')   # CC0, and NASA public domain for Hubble; never the four test photographs
def texture_layers(seed, soft):
    """Fitting only: a wall of real textures at several sizes, softened as lenses are, moving, 6 px of depth."""
    rng = np.random.default_rng(seed); m = np.zeros((H + 60, W + 80, 3), np.float32); y = 0
    while y < m.shape[0]:
        x, row = 0, int(rng.integers(230, 420))
        while x < m.shape[1]:
            a = getattr(data, str(rng.choice(TEXTURES)))(); a = a if a.ndim == 3 else np.repeat(a[..., None], 3, 2); a = a[..., :3].astype(np.float32) / 255
            s = max(float(rng.choice([1., .75, .5])), row / a.shape[0]); a = cv2.resize(a, None, fx=s, fy=s, interpolation=cv2.INTER_AREA) if s < 1 else a
            if rng.random() < .5: a = a[:, ::-1]
            a = a ** float(rng.uniform(.7, 1.5)) * rng.uniform(.6, 1, 3).astype(np.float32)
            w, h = min(a.shape[1], m.shape[1] - x), min(row, m.shape[0] - y, a.shape[0]); top = int(rng.integers(0, a.shape[0] - h + 1)); m[y:y + h, x:x + w] = a[top:top + h, :w]; x += w
        y += row
    return [(cv2.GaussianBlur(m, (0, 0), soft), None, -40, -20, 6., float(rng.uniform(-2, 2)))]

def photo_layers():
    """The four free photographs at their own size, slightly softened as a camera lens and film would, 6 px of depth."""
    m = np.zeros((H, W + 80, 3), np.float32); x = y = row = 0; names = ('coffee', 'astronaut', 'rocket', 'chelsea') * 6
    for n in names:
        p = getattr(data, n)()[..., :3].astype(np.float32) / 255
        if x >= W + 80: x, y, row = 0, y + row, 0
        if y >= H: break
        h, w = min(p.shape[0], H - y), min(p.shape[1], W + 80 - x); m[y:y + h, x:x + w] = p[:h, :w]; x += p.shape[1]; row = max(row, p.shape[0]) if row else p.shape[0]
    return [(cv2.GaussianBlur(m, (0, 0), .7), None, -40, 0, 6., 1.3)]

def layers(kind):
    if kind == 'photos': return photo_layers()
    if kind == 'unseen': return drawn_unseen_layers()
    rng = np.random.default_rng(SEED)
    return drawn_layers(rng) if kind == 'drawn' else film_layers(rng)

def place(img, x, y):
    m = np.float32([[1, 0, x], [0, 1, y]])
    return cv2.warpAffine(img, m, (W, H), flags=cv2.INTER_LANCZOS4 if img.ndim == 3 else cv2.INTER_LINEAR)

def render(kind, t, stack=None):
    """Left eye, right eye, and for the left eye the true shift to the right eye and a 'seen by both' mask."""
    stack = stack or layers(kind); eyes = []; ids = []
    for s in (.5, -.5):
        img = np.zeros((H, W, 3), np.float32); idx = np.zeros((H, W), np.int32)
        for i, (c, a, x, y, d, v) in enumerate(stack):
            px, py = x + v * t + s * d, y + .25 * v * t
            c2 = place(c, px, py); a2 = np.ones((H, W, 1), np.float32) if a is None else np.clip(place(a, px, py), 0, 1)[..., None]
            img = img * (1 - a2) + c2 * a2; idx[a2[..., 0] > .5] = i
        eyes.append(np.clip(img, 0, 1)); ids.append(idx)
    d = np.float32([l[4] for l in stack])[ids[0]]
    gx = np.clip(np.arange(W)[None] - d, 0, W - 1).round().astype(int)
    both = np.take_along_axis(ids[1], gx, 1) == ids[0]
    if kind == 'dark': eyes = [e ** 1.6 * .30 for e in eyes]
    if kind == 'grain':
        g = np.random.default_rng(1000 + t).normal(0, .018, (2, H, W, 1)).astype(np.float32); eyes = [np.clip(e + n, 0, 1) for e, n in zip(eyes, g)]
    return eyes[0], eyes[1], d, both

def squeeze(e, w=W // 2, h=H): return cv2.resize(e, (w, h), interpolation=cv2.INTER_AREA)
def to8(a): return (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)
def pack(l, r): return to8(np.hstack([squeeze(l), squeeze(r)]))

def encode_decode(frames, args):
    """H.264 round trip in BT.709 4:2:0, like the films. Returns decoded RGB and the real bitrate."""
    h, w = frames[0].shape[:2]
    with tempfile.TemporaryDirectory() as t:
        f = pathlib.Path(t) / 'a.mkv'
        cs = ['-vf', 'scale=out_color_matrix=bt709:out_range=tv,format=yuv420p', '-colorspace', 'bt709']
        subprocess.run(['ffmpeg', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', str(FPS), '-i', '-', *cs,
                        '-c:v', 'libx264', '-preset', 'medium', *args, '-y', str(f)], input=np.stack(frames).tobytes(), check=True)
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(f), '-vf', 'scale=in_color_matrix=bt709:in_range=tv:flags=bicubic+accurate_rnd+full_chroma_int', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'],
                             capture_output=True, check=True).stdout
        return np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3), f.stat().st_size * 8 * FPS / len(frames) / 1e6

if __name__ == '__main__':
    import sys
    for k in ('film', 'drawn'):
        l, r, d, both = render(k, 5); print(k, 'shift', d.min(), d.max(), 'seen by both', round(float(both.mean()), 4))
        cv2.imwrite(f'{sys.argv[1]}/{k}.png', to8(np.hstack([l, r]))[:, :, ::-1])
