"""PRISM-05: does a clean-up step bring a compressed film closer to its original?

Synthetic scenes are drawn, encoded with x264 at several qualities, decoded, then filtered. Every
filter is scored against the clean drawing (PSNR and SSIM on brightness), including "do nothing".
Our candidates run as GLSL ES 1.00 in headless Chromium; FFmpeg's own filters are the reference.
Host measurement on synthetic pictures: not a device result and not a claim about real films.
Needs ffmpeg with libx264, playwright, numpy, opencv.   Usage: python3 restore_bench.py
"""
import base64, pathlib, re, subprocess, sys, tempfile, cv2, numpy as np
from playwright.sync_api import sync_playwright
P = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/java/com/sole/cinevault/picture'
grab = lambda f, pat: re.search(pat, (P / f).read_text(), re.S).group(1)
W, H, N = 1280, 720, 24

JS = '''()=>{const c=document.createElement('canvas');const g=c.getContext('webgl',{preserveDrawingBuffer:true});const ps={};
window.prog=(k,v,f)=>{const mk=(t,s)=>{const o=g.createShader(t);g.shaderSource(o,s);g.compileShader(o);if(!g.getShaderParameter(o,g.COMPILE_STATUS))throw k+g.getShaderInfoLog(o);return o};
const p=g.createProgram();g.attachShader(p,mk(g.VERTEX_SHADER,v));g.attachShader(p,mk(g.FRAGMENT_SHADER,f));g.bindAttribLocation(p,0,'aFramePosition');g.linkProgram(p);ps[k]=p};
g.bindBuffer(g.ARRAY_BUFFER,g.createBuffer());g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1]),g.STATIC_DRAW);g.enableVertexAttribArray(0);g.vertexAttribPointer(0,4,g.FLOAT,false,0,0);
g.bindTexture(g.TEXTURE_2D,g.createTexture());g.pixelStorei(g.UNPACK_ALIGNMENT,1);for(const [k,x] of [[g.TEXTURE_MIN_FILTER,g.LINEAR],[g.TEXTURE_MAG_FILTER,g.LINEAR],[g.TEXTURE_WRAP_S,g.CLAMP_TO_EDGE],[g.TEXTURE_WRAP_T,g.CLAMP_TO_EDGE]])g.texParameteri(g.TEXTURE_2D,k,x);
window.run=(k,src,w,h,W,H,u)=>{c.width=W;c.height=H;const d=Uint8Array.from(atob(src),x=>x.charCodeAt(0));g.texImage2D(g.TEXTURE_2D,0,g.RGB,w,h,0,g.RGB,g.UNSIGNED_BYTE,d);const p=ps[k];g.useProgram(p);
for(const n in u){const l=g.getUniformLocation(p,n),a=u[n];if(l===null)continue;Array.isArray(a)?g['uniform'+a.length+'fv'](l,a):g.uniform1f(l,a)}g.viewport(0,0,W,H);g.drawArrays(g.TRIANGLE_STRIP,0,4);
const o=new Uint8Array(W*H*4);g.readPixels(0,0,W,H,g.RGBA,g.UNSIGNED_BYTE,o);let s='';for(let i=0;i<o.length;i+=32768)s+=String.fromCharCode.apply(null,o.subarray(i,i+32768));return btoa(s)}}'''
VERT = grab('PictureShader.kt', r'VERTEX_SHADER="""(.*?)"""')

class Gl:
    def __enter__(self):
        self.pw = sync_playwright().start()
        self.b = self.pw.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'])
        self.page = self.b.new_page(); self.page.evaluate(JS); return self
    def __exit__(self, *_): self.b.close(); self.pw.stop()
    def add(self, name, frag, vert=None): self.page.evaluate('([k,v,f])=>prog(k,v,f)', [name, vert or VERT, frag])
    def run(self, name, img, uniforms, size=None):
        h, w = img.shape[:2]; OW, OH = size or (w, h)
        raw = self.page.evaluate('a=>run(...a)', [name, base64.b64encode(img.tobytes()).decode(), w, h, OW, OH, {'uTexel': [1 / w, 1 / h], **uniforms}])
        return np.frombuffer(base64.b64decode(raw), np.uint8).reshape(OH, OW, 4)[..., :3].copy()

def scene(kind, t):
    """Drawn at double size and averaged down, moving slowly, so edges are properly antialiased."""
    y, x = np.mgrid[0:H * 2, 0:W * 2].astype(np.float32); x = x / 2 + t * 1.3; y = y / 2 + t * .4
    if kind == 'film':
        base = .34 + .16 * np.sin(x / 210) * np.cos(y / 160)
        cloth = .035 * np.sin(x * .9 + y * .25) * (np.sin(x / 97) > .2) + .03 * np.sin((x - y) * .55) * (np.cos(y / 83) > .3)
        rgb = np.stack([base * 1.12 + cloth, base + cloth, base * .86 + cloth], -1)
        for k in range(6):
            d = np.hypot(x - 180 - k * 210, y - 250 - 90 * np.sin(k * 2.)); m = np.clip((66 - d) / 3 + .5, 0, 1)[..., None]
            rgb = rgb * (1 - m) + m * np.array([.70, .52, .42], np.float32) * (1 - .35 * np.clip(d / 70, 0, 1))[..., None]
    elif kind == 'anime':
        rgb = np.stack([.55 + .1 * y / H, .72 + .08 * y / H, .92 - .06 * y / H], -1)
        for k, col in enumerate([(.93, .78, .68), (.85, .25, .28), (.2, .3, .6), (.95, .9, .5), (.3, .6, .4)]):
            d = np.hypot((x - 170 - k * 240) * (.9 + .1 * k), y - 330 - 60 * (k % 2)) - 95
            m = np.clip(-d + .5, 0, 1)[..., None]; rgb = rgb * (1 - m) + m * np.array(col, np.float32)
            l = np.clip(1.6 - np.abs(d), 0, 1)[..., None]; rgb = rgb * (1 - l) + l * .06
        for k in range(14):
            l = np.clip(1.1 - np.abs(np.sin(.35 + k * .11) * (x - 90 * k) + np.cos(.35 + k * .11) * (y - 600)), 0, 1)[..., None] * (y > 520)[..., None]
            rgb = rgb * (1 - l) + l * .1
    else:
        r = np.hypot(x - 500, y - 300) / 1100; rgb = np.stack([.10 + .16 * r, .12 + .20 * r, .22 + .22 * r], -1)
    return np.clip(cv2.resize(rgb.astype(np.float32), (W, H), interpolation=cv2.INTER_AREA), 0, 1)

def ff(frames, args_in, args_out):
    return subprocess.run(['ffmpeg', '-v', 'error', *args_in, *args_out], input=frames, stdout=subprocess.PIPE, check=True).stdout
RAW = ['-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{W}x{H}', '-r', '24']
YUV = ['-sws_flags', 'accurate_rnd+full_chroma_int+bicubic']

def compress(clip, crf, tmp):
    f = f'{tmp}/c.mkv'
    ff(clip.tobytes(), [*RAW, '-i', '-'], [*YUV, '-pix_fmt', 'yuv420p', '-c:v', 'libx264', '-preset', 'fast', '-crf', str(crf), '-y', f]); return f
def decode(f, vf=None):
    return np.frombuffer(ff(b'', ['-i', f], [*(['-vf', vf] if vf else []), *YUV, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-']), np.uint8).reshape(-1, H, W, 3)

def luma(a): return a.astype(np.float32) @ np.array([.2126, .7152, .0722], np.float32) / 255
def score(out, ref):
    a, b = luma(out), luma(ref); g = lambda z: cv2.GaussianBlur(z, (11, 11), 1.5)
    ma, mb = g(a), g(b); va, vb, c = g(a * a) - ma ** 2, g(b * b) - mb ** 2, g(a * b) - ma * mb
    s = ((2 * ma * mb + 1e-4) * (2 * c + 9e-4) / ((ma ** 2 + mb ** 2 + 1e-4) * (va + vb + 9e-4))).mean()
    return 10 * np.log10(1 / np.mean((a - b) ** 2)), s

HEAD = 'precision highp float;uniform sampler2D uTexSampler;uniform vec2 uTexel;uniform float uS;varying vec2 vTexSamplingCoord;vec3 T(float x,float y){return texture2D(uTexSampler,vTexSamplingCoord+vec2(x,y)*uTexel).rgb;}\n'
def bilateral(taps):
    body = ''.join(f'p=T({x}.0,{y}.0);d=p-c;w={np.exp(-(x*x+y*y)/6):.4f}*exp(-dot(d,d)*k);s+=p*w;n+=w;' for x, y in taps)
    return HEAD + 'void main(){vec3 c=T(0.0,0.0),s=c,p,d;float n=1.0,w,k=1.0/(6.0*uS*uS);' + body + 'gl_FragColor=vec4(s/n,1.0);}'
R1 = [(x, y) for x in (-1, 0, 1) for y in (-1, 0, 1) if x or y]
CANDIDATES = {'bilateral, 8 reads': bilateral(R1), 'bilateral, 12 reads': bilateral(R1 + [(2, 0), (-2, 0), (0, 2), (0, -2)]),
              'bilateral, 24 reads': bilateral([(x, y) for x in range(-2, 3) for y in range(-2, 3) if x or y])}

if __name__ == '__main__':
    pick = [6, 13, 19]
    with tempfile.TemporaryDirectory() as tmp, Gl() as gl:
        for k, f in CANDIDATES.items(): gl.add(k, f)
        for kind in ('film', 'film + grain', 'anime', 'dark gradient'):
            clean = np.stack([scene(kind.split(' +')[0], t) for t in range(N)])
            if 'grain' in kind: clean = np.clip(clean + np.random.default_rng(1).normal(0, .018, (N, H, W, 1)), 0, 1)
            clean = (clean * 255 + .5).astype(np.uint8)
            for crf in (20, 28, 34):
                f = compress(clean, crf, tmp); dec = decode(f)
                sc = lambda fr: np.mean([score(fr(i), clean[i]) for i in pick], 0)
                base = sc(lambda i: dec[i]); print(f'{kind}, crf {crf}: untouched {base[0]:.2f} dB  {base[1]:.4f}')
                for name, vf in (('ffmpeg deblock', 'deblock'), ('ffmpeg hqdn3d', 'hqdn3d=2:1.5:3:3'), ('ffmpeg nlmeans', 'nlmeans=s=2'), ('ffmpeg gradfun', 'gradfun')):
                    o = decode(f, vf); r = sc(lambda i: o[i]) - base; print(f'   {name:22} {r[0]:+.2f} dB  {r[1]:+.4f}')
                for name in CANDIDATES:
                    print(f'   {name:22} ' + '   '.join('s=%.3f %+.2f dB %+.4f' % (s, *(sc(lambda i: gl.run(name, dec[i], {'uS': s})) - base)) for s in (.012, .02, .035)))
                sys.stdout.flush()
