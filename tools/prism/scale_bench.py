"""PRISM-05: which enlargement brings a small film closest to the full-size drawing?

A scene is drawn at 1280x720, shrunk by averaging, compressed or not, then enlarged back. Scored
on brightness: PSNR, SSIM, and overshoot (share of pixels brighter or darker than anything nearby
in the original, a sign of halos). Host only, synthetic. "reads" is texture reads per output pixel.
EASU is the app's own shader. Usage: python3 scale_bench.py
"""
import subprocess, tempfile, cv2, numpy as np
import restore_bench as rb
from restore_bench import Gl, grab, scene, score, luma, HEAD
S = 'vec2 b,f;vec3 P(float x,float y){return texture2D(uTexSampler,(b+vec2(x,y)+0.5)*uTexel).rgb;}\n#define SETUP vec2 z=vTexSamplingCoord/uTexel-0.5;b=floor(z);f=z-b;\n'
LUM = 'float L(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}\n'
def separable(fn, r):
    loops = f'for(int y={1 - r};y<={r};y++)for(int x={1 - r};x<={r};x++){{float w=K(float(x)-f.x)*K(float(y)-f.y);s+=P(float(x),float(y))*w;n+=w;}}'
    return HEAD + S + fn + f'void main(){{SETUP vec3 s=vec3(0.0);float n=0.0;{loops}vec3 lo=min(min(P(0.,0.),P(1.,0.)),min(P(0.,1.),P(1.,1.))),hi=max(max(P(0.,0.),P(1.,0.)),max(P(0.,1.),P(1.,1.)));vec3 o=s/n;gl_FragColor=vec4(uS>0.5?clamp(o,lo,hi):o,1.0);}}'
CR = 'float K(float x){x=abs(x);return x<1.0?(1.5*x-2.5)*x*x+1.0:x<2.0?((-0.5*x+2.5)*x-4.0)*x+2.0:0.0;}'
LZ = 'float K(float x){x=abs(x);if(x<0.0001)return 1.0;if(x>=3.0)return 0.0;float p=3.14159265*x;return 3.0*sin(p)*sin(p/3.0)/(p*p);}'
# Jinc-windowed jinc, radius 3 lobes (the "ewa_lanczos" idea), Bessel J1 by the usual rational fit.
EWA = HEAD + S + '''float J(float x){if(x<8.0){float y=x*x;float a=x*(72362614232.0+y*(-7895059235.0+y*(242396853.1+y*(-2972611.439+y*(15704.48260+y*(-30.16036606))))));
float c=144725228442.0+y*(2300535178.0+y*(18583304.74+y*(99447.43394+y*(376.9991397+y))));return a/c;}float z=8.0/x,y=z*z,q=x-2.356194491;
float a=1.0+y*(0.00183105+y*(-0.00003516396496));float c=0.04687499995+y*(-0.0002002690873);return sqrt(0.636619772/x)*(cos(q)*a-z*sin(q)*c);}
float jinc(float x){if(x<0.001)return 1.0;float p=3.14159265*x;return 2.0*J(p)/p;}
void main(){SETUP vec3 s=vec3(0.0);float n=0.0;for(int y=-3;y<=4;y++)for(int x=-3;x<=4;x++){float d=length(vec2(float(x),float(y))-f);if(d<3.2383){float w=jinc(d)*jinc(d*1.2196699/3.2383);s+=P(float(x),float(y))*w;n+=w;}}
vec3 lo=min(min(P(0.,0.),P(1.,0.)),min(P(0.,1.),P(1.,1.))),hi=max(max(P(0.,0.),P(1.,0.)),max(P(0.,1.),P(1.,1.)));gl_FragColor=vec4(clamp(s/n,lo,hi),1.0);}'''
EASU = grab('PictureEnlargeEffect.kt', r'const val FRAGMENT = """(.*?)"""')
# What shipped until 26 Dec 2026, kept for comparison. Adapted from bloc97/Anime4K v3.2 Upscale DoG x2 (MIT, Copyright (c) 2019-2021 bloc97).
DOG = '''
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexel;
            varying vec2 vTexSamplingCoord;
            // PRISM-05 (F3): BT.709 luma, the same weights as the main picture pass (upstream uses
            // BT.601). The two passes now agree on which red and blue lines count as edges.
            float lum(vec2 uv) {
                return dot(texture2D(uTexSampler, clamp(uv, 0.0, 1.0)).rgb,
                           vec3(0.2126, 0.7152, 0.0722));
            }
            void main() {
                vec2 uv = vTexSamplingCoord;
                float center = lum(uv);
                float gaussian = 0.0;
                float localMin = center;
                float localMax = center;
                // Anime4K DoG's separable Gaussian weights, evaluated directly
                // as a 5x5 convolution for broad GLES 2.0 compatibility.
                for (int y = -2; y <= 2; ++y) {
                    float wy = (y == 0) ? 0.38774 : ((y == -1 || y == 1) ? 0.24477 : 0.06136);
                    for (int x = -2; x <= 2; ++x) {
                        float wx = (x == 0) ? 0.38774 : ((x == -1 || x == 1) ? 0.24477 : 0.06136);
                        float value = lum(uv + vec2(float(x), float(y)) * uTexel);
                        gaussian += value * wx * wy;
                        localMin = min(localMin, value);
                        localMax = max(localMax, value);
                    }
                }
                float dog = (center - gaussian) * 0.8;
                float adjusted = clamp(center + dog, localMin, localMax);
                vec4 source = texture2D(uTexSampler, uv);
                gl_FragColor = vec4(clamp(source.rgb + vec3(adjusted - center), 0.0, 1.0), source.a);
            }
        '''
CASES = [('linear', HEAD + 'void main(){gl_FragColor=vec4(T(0.0,0.0),1.0);}', 1, 0), ('old: linear + DoG', DOG, 26, 0),
         ('Catmull-Rom', separable(CR, 2), 16, 0), ('Catmull-Rom, limited', separable(CR, 2), 16, 1), ('Lanczos3', separable(LZ, 3), 36, 0),
         ('Lanczos3, limited', separable(LZ, 3), 36, 1), ('Jinc (EWA), limited', EWA, 37, 0), ('shipped: EASU (FSR 1)', EASU, 12, 0)]

def small(img, w, h, crf, tmp):
    s = (cv2.resize(img, (w, h), interpolation=cv2.INTER_AREA) * 255 + .5).astype(np.uint8)
    if crf is None: return s
    a = ['-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', '24']; f = tmp + '/s.mkv'
    rb.ff(s.tobytes(), [*a, '-i', '-'], [*rb.YUV, '-pix_fmt', 'yuv420p', '-c:v', 'libx264', '-crf', str(crf), '-y', f])
    return np.frombuffer(rb.ff(b'', ['-i', f], [*rb.YUV, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-']), np.uint8)[:w * h * 3].reshape(h, w, 3)

def overshoot(o, ref):
    a, r = luma(o), luma(ref); k = np.ones((9, 9), np.uint8)
    return float(np.mean((a > cv2.dilate(r, k) + .02) | (a < cv2.erode(r, k) - .02))) * 100

if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp, Gl() as gl:
        for name, frag, _, _ in CASES: gl.add(name, frag)
        for kind in ('film', 'anime'):
            clean = scene(kind, 5); ref = (clean * 255 + .5).astype(np.uint8)
            for w, h, crf in ((854, 480, None), (640, 360, None), (640, 360, 26)):
                src = small(clean, w, h, crf, tmp); print(f'{kind}, {w}x{h} to 1280x720' + (f', compressed (crf {crf})' if crf else ''))
                for name, _, reads, u in CASES:
                    o = gl.run(name, src, {'uS': u}, (1280, 720)); p, s = score(o, ref); print(f'   {name:24} {reads:2} reads  {p:.2f} dB  {s:.4f}  overshoot {overshoot(o, ref):.2f}%')
