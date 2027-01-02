"""Held-out check: real stereo photographs and a codec that no filter was ever fitted on, chosen on or tried with.
Motorcycle (Middlebury 2014, ships with scikit-image, CC0) and Aloe (Middlebury 2006, from OpenCV's samples: research use, not
stored here). Usage: python3 heldout.py DIR_WITH_aloeL.jpg_and_aloeR.jpg [OUT.json]
Real pairs carry their own depth, so this also measures whether an eye is moved: the shift of each eye against the truth."""
import sys, json, subprocess, tempfile, pathlib, cv2, numpy as np
from skimage import data
import fixtures as fx, shaders as sh
from bench import BAL, LITE, EXTRA, CHAINS, score, eyes, luma
from glrun import Gl
W, H, N, PICK = 1920, 1080, 8, (4, 7)
def pairs(folder):
    l, r, _ = data.stereo_motorcycle(); f = lambda n: cv2.imread(f'{folder}/{n}')[..., ::-1]; a, b = f('aloeL.jpg'), f('aloeR.jpg'); out = []
    for e, m in ((a, l), (b, r)):
        c = np.zeros((H + 30, W + 90, 3), np.uint8); c[:1110 if H + 30 >= 1110 else H + 30, :1282] = e[:H + 30]
        y = 0
        while y < H + 30: h = min(500, H + 30 - y); w = min(741, W + 90 - 1282); c[y:y + h, 1282:1282 + w] = m[:h, :w]; y += 500
        out.append(cv2.GaussianBlur(c.astype(np.float32) / 255, (0, 0), .6))
    return out
def frame(p, t): return [np.clip(cv2.warpAffine(e, np.float32([[1, 0, -40 + 1.3 * t], [0, 1, -10 + .4 * t]]), (W, H), flags=cv2.INTER_LANCZOS4), 0, 1) for e in p]
def codec(frames, args):
    h, w = frames[0].shape[:2]
    with tempfile.TemporaryDirectory() as t:
        f = pathlib.Path(t) / 'a.mkv'
        subprocess.run(['ffmpeg', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', '24', '-i', '-', '-vf', 'scale=out_color_matrix=bt709:out_range=tv,format=yuv420p', '-colorspace', 'bt709', *args, '-y', str(f)], input=np.stack(frames).tobytes(), check=True, stderr=subprocess.DEVNULL)
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(f), '-vf', 'scale=in_color_matrix=bt709:in_range=tv:flags=bicubic+accurate_rnd+full_chroma_int', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True, check=True).stdout
        return np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3), f.stat().st_size * 8 * 24 / len(frames) / 1e6
def moved(o, ref):
    """How far a picture sits from the truth, in its own pixels: across, down."""
    (x, y), _ = cv2.phaseCorrelate(luma(ref), luma(o), cv2.createHanningWindow((W, H), cv2.CV_32F)); return x, y
OFF = (sh.B14, 3840, 1080, sh.B14_OFF)
ARMS = {'bilinear': CHAINS['bilinear'], 'bicubic': CHAINS['bicubic'], 'Lanczos': CHAINS['Lanczos'], 'EASU': CHAINS['EASU'], 'Lanczos + RCAS': CHAINS['Lanczos + RCAS'], 'app without rebuild': [OFF], 'Lite': [*LITE, OFF], 'Balanced': [*BAL, OFF]}
if __name__ == '__main__':
    p = pairs(sys.argv[1]); fr = [frame(p, t) for t in range(N)]; packed = [fx.pack(*f) for f in fr]; res = []
    with Gl() as gl:
        for label, a in (('uncompressed', None), ('H.264 low', ['-c:v', 'libx264', '-preset', 'medium', '-b:v', '2120k']), ('H.264 high', ['-c:v', 'libx264', '-preset', 'medium', '-b:v', '13900k']), ('HEVC low', ['-c:v', 'libx265', '-preset', 'medium', '-b:v', '2120k', '-x265-params', 'log-level=none']), ('HEVC high', ['-c:v', 'libx265', '-preset', 'medium', '-b:v', '8000k', '-x265-params', 'log-level=none'])):
            src, rate = (packed, 0.) if a is None else codec(packed, a); print(f'\n{label}, real {rate:.1f} Mbps     dB    SSIM   detail  false  halo | moved L, R, down (px) | right minus left dB')
            for n, c in ARMS.items():
                S, M = [], []
                for t in PICK:
                    for e, ref in zip(eyes(gl.run(src[t], c, EXTRA)), fr[t]): S.append(score(e, fx.to8(ref))); M.append(moved(e, fx.to8(ref)))
                S, M = np.array(S), np.array(M); s = S.mean(0); row = dict(codec=label, mbps=round(rate, 2), arm=n, db=s[0], ssim=s[1], detail=s[2], false=s[3], halo=s[4], moveL=M[::2, 0].mean(), moveR=M[1::2, 0].mean(), down=float(np.abs(M[:, 1]).max()), eyeGap=S[1::2, 0].mean() - S[::2, 0].mean())
                res.append({k: float(v) if not isinstance(v, str) else v for k, v in row.items()}); print(f'  {n:22}{s[0]:7.2f} {s[1]:7.4f} {s[2]:7.3f} {s[3]:6.3f} {s[4]:5.2f} | {row["moveL"]:+.3f} {row["moveR"]:+.3f} {row["down"]:.3f} | {row["eyeGap"]:+.2f}', flush=True)
    if len(sys.argv) > 2: pathlib.Path(sys.argv[2]).write_text(json.dumps(res, indent=1))
