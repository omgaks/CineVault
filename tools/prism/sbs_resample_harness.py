"""B12-19: how much detail native side-by-side 3D keeps on the way to the glasses.

Runs the app's real fragment shader (Picture off, so no enhancement) as GLSL ES 1.00 in headless
Chromium, then finishes with Media3's bilinear fit to a 3840x1080 surface. Synthetic frames; not a
device measurement. Needs: pip install playwright numpy.   Usage: python3 sbs_resample_harness.py
"""
import base64, pathlib, re, numpy as np
from playwright.sync_api import sync_playwright
P = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/java/com/sole/cinevault/picture'
grab = lambda f, pat: re.search(pat, (P / f).read_text(), re.S).group(1)
NOISE = grab('PictureNoise.kt', r'const val GLSL = """(.*?)"""')
FRAG = grab('PictureShader.kt', r'FRAGMENT_SHADER="""(.*?)"""').replace('${PictureNoise.GLSL}', NOISE)
VERT = grab('PictureShader.kt', r'VERTEX_SHADER="""(.*?)"""')
# The sampling before the B12-19 change, rebuilt from the current shader for comparison.
NEW_SNAP = ' if(uLayout>1.5) eyeUv='
NEW_BASE = 'vec3 e0=scaled?cubicX(uv):eyeSample(uv).rgb;'
assert NEW_SNAP in FRAG and NEW_BASE in FRAG
LINEAR = FRAG.replace(NEW_BASE, 'vec3 e0=eyeSample(uv).rgb;')
BEFORE = LINEAR.replace(NEW_SNAP, ' if(uLayout>0.5) eyeUv=')

JS = '''([v,f,src,w,h,W,H,vp])=>{const c=document.createElement('canvas');c.width=W;c.height=H;
const g=c.getContext('webgl',{preserveDrawingBuffer:true});const mk=(t,s)=>{const o=g.createShader(t);g.shaderSource(o,s);g.compileShader(o);
if(!g.getShaderParameter(o,g.COMPILE_STATUS))throw g.getShaderInfoLog(o);return o};const p=g.createProgram();g.attachShader(p,mk(g.VERTEX_SHADER,v));
g.attachShader(p,mk(g.FRAGMENT_SHADER,f));g.linkProgram(p);g.useProgram(p);const b=g.createBuffer();g.bindBuffer(g.ARRAY_BUFFER,b);
g.bufferData(g.ARRAY_BUFFER,new Float32Array([-1,-1,0,1,1,-1,0,1,-1,1,0,1,1,1,0,1]),g.STATIC_DRAW);const l=g.getAttribLocation(p,'aFramePosition');
g.enableVertexAttribArray(l);g.vertexAttribPointer(l,4,g.FLOAT,false,0,0);const d=Uint8Array.from(atob(src),x=>x.charCodeAt(0));
g.bindTexture(g.TEXTURE_2D,g.createTexture());g.pixelStorei(g.UNPACK_ALIGNMENT,1);g.texImage2D(g.TEXTURE_2D,0,g.LUMINANCE,w,h,0,g.LUMINANCE,g.UNSIGNED_BYTE,d);
for(const [k,x] of [[g.TEXTURE_MIN_FILTER,g.LINEAR],[g.TEXTURE_MAG_FILTER,g.LINEAR],[g.TEXTURE_WRAP_S,g.CLAMP_TO_EDGE],[g.TEXTURE_WRAP_T,g.CLAMP_TO_EDGE]])g.texParameteri(g.TEXTURE_2D,k,x);
g.uniform2f(g.getUniformLocation(p,'uTexel'),1/w,1/h);g.uniform1f(g.getUniformLocation(p,'uLayout'),1);g.uniform4f(g.getUniformLocation(p,'uViewport'),vp[0],vp[1],0,0);
g.viewport(0,0,W,H);g.drawArrays(g.TRIANGLE_STRIP,0,4);const o=new Uint8Array(W*H*4);g.readPixels(0,0,W,H,g.RGBA,g.UNSIGNED_BYTE,o);
const r=o.filter((_,i)=>i%4==0);let s='';for(let i=0;i<r.length;i+=32768)s+=String.fromCharCode.apply(null,r.subarray(i,i+32768));return btoa(s)}'''

def scene(w, h, shift):
    """One eye at full detail: soft shapes, thin diagonal lines, a frequency sweep."""
    y, x = np.mgrid[0:h, 0:w].astype(float); x = (x + .5) / w * 1920 + shift; y = (y + .5) / h * 1080
    v = .5 + .18 * np.sin(x / 90) * np.cos(y / 70)
    v += .22 * np.sin((x - 960) ** 2 / 5200) * (y < 360)
    for k in range(9): v = np.where(np.abs((x * .42 + y - 300 - k * 130)) < 3.2, .08, v)
    return np.clip(v, 0, 1)

def box(img, w):  # how a Half SBS encoder squeezes an eye
    return img.reshape(img.shape[0], w, -1).mean(2)

def bilinear(img, W, H):
    h, w = img.shape
    def axis(n, m):
        s = np.clip((np.arange(m) + .5) * n / m - .5, 0, n - 1); i = np.minimum(np.floor(s).astype(int), max(n - 2, 0)); return i, s - i
    yi, yf = axis(h, H); xi, xf = axis(w, W)
    a = img[yi][:, xi] * (1 - xf) + img[yi][:, xi + 1] * xf; b = img[yi + 1][:, xi] * (1 - xf) + img[yi + 1][:, xi + 1] * xf
    return a * (1 - yf)[:, None] + b * yf[:, None]

def run(page, frag, eyes, out_h, film):
    src = (np.hstack(eyes) * 255 + .5).astype(np.uint8); h, w = src.shape
    W, H = int(out_h * 16 / 9) // 2 * 2 * 2, out_h
    ratio = film / (16 / 9); vp = [min(1, ratio), min(1, 1 / ratio)]
    raw = page.evaluate(JS, [VERT, frag, base64.b64encode(src.tobytes()).decode(), w, h, W, H, vp])
    o = np.frombuffer(base64.b64decode(raw), np.uint8).reshape(H, W) / 255
    return bilinear(o, 3840, 1080) if (W, H) != (3840, 1080) else o

if __name__ == '__main__':
    cases = {'Half SBS 1920x1080 (16:9)': (1080, 960, 16 / 9), 'Half SBS 1920x800 (2.40)': (800, 960, 2.4), 'Full SBS 3840x1080 (16:9)': (1080, 1920, 16 / 9)}
    with sync_playwright() as pw:
        b = pw.chromium.launch(args=['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'])
        page = b.new_page()
        for name, (h, ew, film) in cases.items():
            rows = round(1920 / film)
            ref = [scene(1920, rows, s) for s in (0, 14)]
            pad = (1080 - rows) // 2
            eyes = [box(scene(1920, h, s), ew) if ew < 1920 else scene(1920, h, s) for s in (0, 14)]
            print(name)
            for label, frag, oh in (('before', BEFORE, h), ('linear', LINEAR, h), ('cubic', FRAG, h), ('shipped: 1080 rows', FRAG, 1080)):
                o = run(page, frag, eyes, oh, film)
                crop = lambda e: o[pad:pad + rows, e * 1920:(e + 1) * 1920]
                mse = np.mean([(crop(e) - ref[e]) ** 2 for e in (0, 1)])
                stair = np.mean([np.mean(np.abs(np.diff(crop(e), 2, axis=1))) / np.mean(np.abs(np.diff(ref[e], 2, axis=1))) for e in (0, 1)])
                print(f'  {label:18} PSNR {10 * np.log10(1 / mse):5.1f} dB   edge roughness x{stair:.2f}')
        # Geometry: one thin upright line per eye, 14 pixels apart. Depth is that distance.
        def line(x0): return np.tile(np.exp(-((np.arange(1920) + .5 - x0) / 6) ** 2), (800, 1))
        eyes = [box(line(700), 960), box(line(714), 960)]
        for label, frag, oh in (('before', BEFORE, 800), ('shipped', FRAG, 1080)):
            o = run(page, frag, eyes, oh, 2.4)[540]
            c = [float((o[e * 1920:(e + 1) * 1920] * (np.arange(1920) + .5)).sum() / o[e * 1920:(e + 1) * 1920].sum()) for e in (0, 1)]
            print(f'  line position {label:8} left {c[0]:.2f}  right {c[1]:.2f}  disparity {c[1] - c[0]:.2f} (true 700, 714, 14)')
        # Seam: a white eye beside a black one must not touch it.
        o = run(page, FRAG, [np.zeros((1080, 960)), np.ones((1080, 960))], 1080, 16 / 9)
        print('  seam: brightest pixel of the black eye', o[:, :1920].max(), ' darkest of the white eye', o[:, 1920:].min())
        b.close()
