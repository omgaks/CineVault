"""Candidate passes, GLSL ES 1.00 as the app needs. Input is always the packed left|right frame."""
import pathlib, re
PIC = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/java/com/sole/cinevault/picture'
grab = lambda f, pat: re.search(pat, (PIC / f).read_text(), re.S).group(1)
B14 = grab('PictureShader.kt', r'FRAGMENT_SHADER="""(.*?)"""').replace('${PictureNoise.GLSL}', grab('PictureNoise.kt', r'const val GLSL = """(.*?)"""'))

_off = dict(uLayout=1, uSwap=0, uViewport=[1, 1, 0, 0], uSplit=0, uFrame=7, uToneOn=0, uLight=[0, 0, 0, 0], uHue=[0, 0, 0], uDenoise=0, uGrain=0,
            uSharpen=0, uDeband=0, uColour=0, uAmount=0, uRepairScale=.738, uChromaScale=.671, uSharpenGuard=.76, uAnimeEnabled=0, uMovieEnabled=0, uClarity=0)
# PictureMovieEnginePolicy / PictureAdaptiveRepairPolicy values for a 1080-row film at Balanced. Colour is left at 0 on
# purpose: the look's colour lift is a taste change, not detail, and would only blur the comparison.
_film = dict(_off, uMovieEnabled=1, uMovieDetail=.0995, uMovieTexture=.8736, uMovieGrainProtect=.888, uMovieSkinProtect=.94, uMovieHalo=.888,
             uMovieChromaGuard=.9196, uMovieSharpenCeiling=.7584, uMovieStructureFloor=.01168, uMovieTextureCeiling=.05608, uMovieFaceRecovery=.2032)
_anime = dict(_off, uRepairScale=.9, uChromaScale=.791, uSharpenGuard=.88, uAnimeEnabled=1, uAnimeLine=.2788, uAnimeFlat=.9, uAnimeHalo=.78,
              uAnimeReconstruct=.2214, uAnimeDiagonal=.1771, uAnimeChromaGuard=.82)
B14_OFF = _off
B14_FILM = dict(_film, uAmount=.9, uSharpen=.5, uDeband=.5)            # Natural, chosen by hand
B14_AUTO = dict(B14_FILM, uAmount=.63)                                # what the owner's unmatched films get
B14_CRYSTAL = dict(_film, uAmount=.9, uSharpen=.9, uDeband=.4)
B14_ANIME = dict(_anime, uAmount=.9, uSharpen=.425, uDeband=.65)

HEAD = '''precision highp float;
uniform sampler2D uTexSampler; uniform vec2 uTexel; uniform vec2 uOut; varying vec2 vTexSamplingCoord;
float eye0; vec2 lo, hi;
void eyeInit(){ eye0 = vTexSamplingCoord.x < 0.5 ? 0.0 : 0.5; lo = vec2(eye0, 0.0) + 0.5*uTexel; hi = vec2(eye0 + 0.5, 1.0) - 0.5*uTexel; }
vec3 at(vec2 p){ return texture2D(uTexSampler, clamp(p*uTexel, lo, hi)).rgb; }
float Y(vec3 c){ return dot(c, vec3(0.2126,0.7152,0.0722)); }
'''
LINEAR = HEAD + 'void main(){ eyeInit(); gl_FragColor = vec4(at(vTexSamplingCoord/uTexel), 1.0); }'

# Lanczos-3 across the columns with an anti-ringing blend, linear down the rows (identity at 1080 rows).
LANCZOS = HEAD + '''
float L(float x){ x = abs(x); if (x < 1e-4) return 1.0; if (x >= 3.0) return 0.0; float a = 3.14159265*x; return 3.0*sin(a)*sin(a/3.0)/(a*a); }
void main(){ eyeInit(); vec2 p = vTexSamplingCoord/uTexel; float b = floor(p.x - 0.5) + 0.5, f = p.x - b; vec3 s = vec3(0.0), l = vec3(1.0), h = vec3(0.0); float n = 0.0;
 for (int i = -2; i <= 3; i++){ float k = float(i), w = L(k - f); vec3 c = at(vec2(b + k, p.y)); s += c*w; n += w; if (i == 0 || i == 1){ l = min(l, c); h = max(h, c); } }
 s /= n; gl_FragColor = vec4(mix(s, clamp(s, l, h), 0.8), 1.0); }'''

EASU_SRC = grab('PictureEnlargeEffect.kt', r'const val FRAGMENT = """(.*?)"""')
def easu():
    s = re.sub(r'vec3 px\(float x, float y\) \{.*?\}', '''vec3 px(float x, float y) {
      vec2 lo = vec2(vTexSamplingCoord.x < 0.5 ? 0.0 : 0.5, 0.0);
      return texture2D(uTexSampler, clamp((base + vec2(x, y) + 0.5) * uTexel, lo + 0.5 * uTexel, lo + vec2(0.5, 1.0) - 0.5 * uTexel)).rgb; }''', EASU_SRC, flags=re.S)
    assert 'lo + vec2' in s; return s

# Half SBS is missing columns only, so this looks for the slope along which the two neighbouring columns agree
# (as a de-interlacer does for missing rows) and interpolates along it.
SLANT = HEAD + '''
uniform float uSlantCost;
void main(){ eyeInit(); vec2 p = vTexSamplingCoord/uTexel; float b = floor(p.x - 0.5) + 0.5, f = p.x - b; float best = 1e9, slope = 0.0, flat0 = 0.0;
 for (int i = 0; i < 7; i++){ float s = i == 0 ? 0.0 : (i < 4 ? float(i) : float(3 - i)) * 0.9; float e = 0.0;
  for (int j = -1; j <= 1; j++){ float y = p.y + float(j); vec3 d = abs(at(vec2(b, y - s*f)) - at(vec2(b + 1.0, y + s*(1.0 - f)))); e += d.r + d.g + d.b; }
  if (i == 0) flat0 = e; e = e + uSlantCost*abs(s); if (e < best){ best = e; slope = s; } }
 slope *= smoothstep(0.0, 0.25, 1.0 - best/max(flat0, 1e-4));
 vec3 A = at(vec2(b - 1.0, p.y - slope*(1.0 + f))), B = at(vec2(b, p.y - slope*f)), C = at(vec2(b + 1.0, p.y + slope*(1.0 - f))), D = at(vec2(b + 2.0, p.y + slope*(2.0 - f)));
 vec3 v = B + 0.5*f*(C - A + f*(2.0*A - 5.0*B + 4.0*C - D + f*(3.0*(B - C) + D - A)));
 gl_FragColor = vec4(mix(v, clamp(v, min(B, C), max(B, C)), 0.7), 1.0); }'''

# Compression clean-up at the file's own size: neighbours that differ no more than coding noise are averaged.
CLEAN = HEAD + '''
uniform float uSigma;
void main(){ eyeInit(); vec2 p = vTexSamplingCoord/uTexel; vec3 c = at(p); vec3 g = (at(p+vec2(1,0))+at(p-vec2(1,0))+at(p+vec2(0,1))+at(p-vec2(0,1))+2.0*c)/6.0; vec3 s = c; float n = 1.0;
 for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++){ if (i == 0 && j == 0) continue; vec2 o = vec2(float(i), float(j)); vec3 q = at(p + o); vec3 d = q - g;
  float w = exp(-dot(o, o)/5.0 - dot(d, d)/(2.0*uSigma*uSigma)); s += q*w; n += w; }
 gl_FragColor = vec4(s/n, 1.0); }'''

# AMD FSR 1.0 RCAS (MIT), one sharpening at the output size, inside each eye.
RCAS = HEAD + '''
uniform float uSharp;
void main(){ eyeInit(); vec2 p = vTexSamplingCoord/uTexel; vec3 b = at(p-vec2(0,1)), d = at(p-vec2(1,0)), e = at(p), f = at(p+vec2(1,0)), h = at(p+vec2(0,1));
 vec3 mn = min(min(b, d), min(f, h)), mx = max(max(b, d), max(f, h));
 vec3 hitMin = min(mn, e)/(4.0*mx + 1e-4), hitMax = (1.0 - max(mx, e))/(4.0*mn - 4.0 - 1e-4); vec3 l3 = max(-hitMin, hitMax);
 float lobe = max(-0.1875, min(max(l3.r, max(l3.g, l3.b)), 0.0))*uSharp;
 float bl = Y(b), dl = Y(d), el = Y(e), fl = Y(f), hl = Y(h); float nz = 0.25*(bl + dl + fl + hl) - el;
 nz = clamp(abs(nz)/max(max(max(bl, dl), max(el, max(fl, hl))) - min(min(bl, dl), min(el, min(fl, hl))), 1e-4), 0.0, 1.0); lobe *= 1.0 - 0.5*nz;
 gl_FragColor = vec4(clamp((lobe*(b + d + f + h) + e)/(4.0*lobe + 1.0), 0.0, 1.0), 1.0); }'''

# Catmull-Rom without a limiter: the textbook bicubic.
BICUBIC = HEAD + '''
void main(){ eyeInit(); vec2 p = vTexSamplingCoord/uTexel; float b = floor(p.x - 0.5) + 0.5, f = p.x - b; vec3 A = at(vec2(b - 1.0, p.y)), B = at(vec2(b, p.y)), C = at(vec2(b + 1.0, p.y)), D = at(vec2(b + 2.0, p.y));
 gl_FragColor = vec4(B + 0.5*f*(C - A + f*(2.0*A - 5.0*B + 4.0*C - D + f*(3.0*(B - C) + D - A))), 1.0); }'''

EFFECT, NUMBERS = 'stereo/HalfSbsRebuildEffect.kt', 'stereo/HalfSbsTable.kt'
def _code(text, name): return re.search(r'const val ' + name + r' = """(.*?)"""', text, re.S).group(1).replace('vAt', 'vTexSamplingCoord')
def _harness(t): return t.replace('uTexel', 'uOrigTexel').replace('uFilm', 'uOrig').replace('uLuma', 'uTexSampler')     # glrun.py's names
def _bytes(text, *shape): import base64, numpy as np; return np.frombuffer(base64.b64decode(''.join(re.findall(r'"(.*?)"', re.search(r'const val BASE64 =(.*?)\n}', text, re.S).group(1)))), np.uint8).reshape(shape)
def rebuild(tier='BALANCED', w=1920, h=1080):
    """The app's own passes for a packed w x h film, read from the app source: what is measured is what the app would run."""
    t, n = (PIC / EFFECT).read_text(), (PIC / NUMBERS).read_text(); const = lambda k: ''.join(re.findall(r'"(.*?)"', re.search(r'const val ' + k + r' =(.*?)(?=\n    (?:const|/\*\*))', n, re.S).group(1)))
    f = re.sub(r'\$\{HalfSbsTable\.(\w+)\}', lambda m: const(m.group(1)), _harness(_code(t, tier)))
    return ([(_harness(_code(t, 'PACK')), w + 6, h, dict(exact=1))] if tier == 'BALANCED' else []) + [(f, w * 2, h, dict(exact=1))]
def milestone2(w=1920, h=1080):
    """The version b15 carries, from Git, kept as the quality reference."""
    import subprocess
    old = lambda f: subprocess.run(['git', 'show', '08ce7e52:app/src/main/java/com/sole/cinevault/picture/' + f], capture_output=True, text=True, check=True, cwd=PIC).stdout; t, n = old(EFFECT), old(NUMBERS)
    return [(_code(t, 'PACK').replace('uFilm', 'uTexSampler'), w + 2, h, dict(exact=1)), (_harness(_code(t, 'REBUILD')), w * 2, h, dict(exact=1, uScale=float(re.search(r'SCALE = ([\d.]+)f', n).group(1))))], _bytes(n, 144, 5, 4)
def extra(): return {'uMap': _bytes((PIC / NUMBERS).read_text(), 20, 5, 4), 'uTable': milestone2()[1]}      # uMap is read blended, uTable exactly

def b16():
    """PRISM as build b16 carries it (aa2313c8), kept from Git as the reference for the new looks."""
    import subprocess
    old = subprocess.run(['git', 'show', 'aa2313c8:app/src/main/java/com/sole/cinevault/picture/PictureShader.kt'], capture_output=True, text=True, check=True, cwd=PIC).stdout
    return re.search(r'FRAGMENT_SHADER="""(.*?)"""', old, re.S).group(1).replace('${PictureNoise.GLSL}', grab('PictureNoise.kt', r'const val GLSL = """(.*?)"""'))
def recipe(look, quality='MEDIUM', content='FILM', rebuilt=False, strength=.9, **more):
    """A 3D look's uniforms, read from PictureStereoLooks.kt: what is measured is what the app would send."""
    t = (PIC / 'PictureStereoLooks.kt').read_text(); drawn = content != 'FILM'; weak = quality == 'LOW'
    if look == 'ADAPTIVE':
        rows = re.findall(r'(\S.*?) -> Recipe\((.*)\)\n', t[t.index('private fun auto('):]); a = next(v for k, v in rows if (k == 'else') or ('LOW' in k and weak and (drawn or 'drawn' not in k)) or ('HIGH' in k and quality == 'HIGH'))
    else: a = re.search((r'PicturePreset\.' + look if look != 'NATURAL' else 'else') + r' -> Recipe\((.*)\)\n', t).group(1)
    tone = {k: float(v) for k, v in re.findall(r'(\w+) = (-?[.\d]+)f', a)}; n = [float(x.strip()[:-1]) for x in a.split('PictureTone')[0].split(',') if re.fullmatch(r'\s*[.\d]+f\s*', x)] + [0.]
    s, d, c, cl = n[:4]
    if look != 'ADAPTIVE' and weak: cl *= .65; d = min(1, d + .15)
    if drawn: cl *= .7; c *= .7; d = min(1, d + .15)
    if rebuilt and not drawn: s *= .5
    g = lambda k: tone.get(k, 0.)
    return dict(_anime if drawn else dict(_film, uMovieDetail=0), uAmount=strength, uSharpen=s, uDeband=d, uColour=c, uClarity=cl * .85, uDenoise=g('denoise') * .85, uToneOn=float(any(k != 'denoise' for k in tone)),
                uLight=[g('brightness'), g('contrast'), g('shadows'), g('highlights')], uHue=[g('saturation'), g('warmth'), g('tint')], **more)
LOOKS_B16 = {n: dict(_film, uAmount=.9, uSharpen=s, uDeband=d, uColour=c) for n, s, d, c in (('NATURAL', .5, .5, .15), ('CINEMA', .4, .6, .05), ('SHARP', .9, .4, .15), ('COMFORT', .2, .5, .05))}
