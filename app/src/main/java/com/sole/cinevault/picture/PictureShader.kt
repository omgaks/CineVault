package com.sole.cinevault.picture

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

class PictureLiveParams {
    @Volatile var current: PictureShaderParams = PictureShaderParams.OFF
    // 0 = flat, 1 = side-by-side, 2 = top/bottom. Read once per frame.
    @Volatile var layout: Int = 0
    @Volatile var frames: Long = 0L
    /** P7 transient workload scale; never persisted or used to change the effect list. */
    @Volatile var performanceScale: Float = 1f
}

/** P6 single-pass enhancement: P3 repair/chroma -> Anime/Animation or Movie recovery -> CAS -> vibrance -> dither/grain. */
@OptIn(UnstableApi::class)
class PictureEnhanceEffect(private val live: PictureLiveParams) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        if (useHdr) throw VideoFrameProcessingException("Picture enhancement does not support HDR video")
        return PictureShaderProgram(live)
    }
}

@OptIn(UnstableApi::class)
internal class PictureShaderProgram(private val live: PictureLiveParams) :
    BaseGlShaderProgram(false, 1) {

    private val glProgram = try { GlProgram(VERTEX_SHADER, FRAGMENT_SHADER) }
    catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }

    private val viewport = FloatArray(4)
    private var texel = floatArrayOf(1f/1280f,1f/720f)
    private var sourceHeight = 720
    private val clock = LiveGpuClock(LiveGpuTiming.Part.PICTURE)

    init {
        glProgram.setBufferAttribute("aFramePosition",GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    public override fun configure(inputWidth:Int,inputHeight:Int):Size {
        texel=floatArrayOf(1f/inputWidth.coerceAtLeast(1),1f/inputHeight.coerceAtLeast(1))
        sourceHeight=inputHeight.coerceAtLeast(1)
        if (live.layout == 1) {
            // Native SBS on the glasses: this pass is the last one, and Media3 fits (never
            // stretches) it onto the surface. Output the surface's dual-eye shape so each eye
            // fills its own half; the per-eye fit below then centres the film in each half.
            val eyeAspect = com.sole.cinevault.glasses.display.ExternalViewportSessionState.outputAspect
            val (w, h) = com.sole.cinevault.glasses.display.PackedEyeGeometry.nativeSbsOutputSize(inputHeight, eyeAspect)
            com.sole.cinevault.glasses.GlassesTrace.event("eye stage sbs input=${inputWidth}x$inputHeight output=${w}x$h surfaceEyeAspect=${"%.3f".format(java.util.Locale.ROOT, eyeAspect)}")
            return Size(w, h)
        }
        return Size(inputWidth,inputHeight)
    }

    public override fun drawFrame(inputTexId:Int,presentationTimeUs:Long) {
        val p=live.current
        val performanceScale = live.performanceScale.coerceIn(0.65f, 1f)
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler",inputTexId,0)
            glProgram.setFloatsUniform("uTexel",texel)
            val layout = live.layout
            val screen = com.sole.cinevault.glasses.display.ExternalViewportSessionState
            val view = screen.gpuTransform()
            val ratio = if (screen.stretch) 1f else screen.eyeAspect / screen.outputAspect
            viewport[0] = view.scale * minOf(1f, ratio)
            viewport[1] = view.scale * minOf(1f, 1f / ratio)
            viewport[2] = view.panX
            viewport[3] = -view.panY
            glProgram.setFloatsUniform("uViewport", viewport)
            glProgram.setFloatUniform("uLayout", layout.toFloat())
            glProgram.setFloatUniform("uSwap", if (layout == 1 &&
                com.sole.cinevault.glasses.stereo.StereoModePrefs.swapTopBottomEyes) 1f else 0f)
            glProgram.setFloatUniform("uAmount",p.amount)
            glProgram.setFloatUniform("uSharpen", p.sharpen)
            glProgram.setFloatUniform("uDeband",p.deband)
            glProgram.setFloatUniform("uColour",p.colour)
            glProgram.setFloatUniform("uGrain",p.grain)
            glProgram.setFloatUniform("uDenoise",p.denoise * performanceScale)
            glProgram.setFloatUniform("uClarity", p.clarity * performanceScale)
            val tone = p.light
            glProgram.setFloatUniform("uToneOn", if (tone.neutral) 0f else 1f)
            glProgram.setFloatsUniform("uLight", floatArrayOf(tone.brightness, tone.contrast, tone.shadows, tone.highlights))
            glProgram.setFloatsUniform("uHue", floatArrayOf(tone.saturation, tone.warmth, tone.tint))
            glProgram.setFloatUniform("uSplit",p.split)
            val adaptive=PictureAdaptiveRepairPolicy.forState(p.content,p.amount)
            glProgram.setFloatUniform("uRepairScale",adaptive.repair * performanceScale)
            glProgram.setFloatUniform("uChromaScale",adaptive.chroma * performanceScale)
            glProgram.setFloatUniform("uSharpenGuard",adaptive.sharpenGuard)

            val anime=PictureAnimeEnginePolicy.forState(p.content,p.amount,sourceHeight)
            glProgram.setFloatUniform("uAnimeEnabled",anime.enabled)
            glProgram.setFloatUniform("uAnimeLine",anime.lineStrength)
            glProgram.setFloatUniform("uAnimeFlat",anime.flatProtection)
            glProgram.setFloatUniform("uAnimeHalo",anime.haloGuard)
            glProgram.setFloatUniform("uAnimeReconstruct",anime.reconstruction * performanceScale)
            glProgram.setFloatUniform("uAnimeDiagonal",anime.diagonalAssist)
            glProgram.setFloatUniform("uAnimeChromaGuard",anime.chromaEdgeGuard)

            val movie=PictureMovieEnginePolicy.forState(p.content,p.amount,sourceHeight)
            glProgram.setFloatUniform("uMovieEnabled",movie.enabled)
            glProgram.setFloatUniform("uMovieDetail",if (p.movieDetail) movie.detailRecovery * performanceScale else 0f)
            glProgram.setFloatUniform("uMovieTexture",movie.textureProtection)
            glProgram.setFloatUniform("uMovieGrainProtect",movie.grainProtection)
            glProgram.setFloatUniform("uMovieSkinProtect",movie.skinProtection)
            glProgram.setFloatUniform("uMovieHalo",movie.haloGuard)
            glProgram.setFloatUniform("uMovieChromaGuard",movie.chromaGuard)
            glProgram.setFloatUniform("uMovieSharpenCeiling",movie.sharpenCeiling)
            glProgram.setFloatUniform("uMovieStructureFloor",movie.structureFloor)
            glProgram.setFloatUniform("uMovieTextureCeiling",movie.textureCeiling)
            glProgram.setFloatUniform("uMovieFaceRecovery",movie.faceRecoveryScale)

            glProgram.setFloatUniform("uFrame",PictureNoise.frameIndex(presentationTimeUs))
            glProgram.bindAttributesAndUniforms()
            clock.begin()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4)
            clock.end()
            live.frames++
        } catch(e:GlUtil.GlException){throw VideoFrameProcessingException(e,presentationTimeUs)}
    }

    override fun release(){super.release();clock.release();try{glProgram.delete()}catch(e:GlUtil.GlException){
        throw VideoFrameProcessingException(e)
    }}

    private companion object {
        const val VERTEX_SHADER="""attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main(){gl_Position=aFramePosition;vTexSamplingCoord=aFramePosition.xy*0.5+0.5;}"""

        const val FRAGMENT_SHADER="""
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform float uLayout,uSwap;
uniform vec4 uViewport;
uniform float uAmount,uSharpen,uDeband,uColour,uGrain,uSplit,uFrame;
uniform float uDenoise,uToneOn,uClarity;
uniform vec4 uLight;
uniform vec3 uHue;
uniform float uRepairScale,uChromaScale,uSharpenGuard;
uniform float uAnimeEnabled,uAnimeLine,uAnimeFlat,uAnimeHalo;
uniform float uAnimeReconstruct,uAnimeDiagonal,uAnimeChromaGuard;
uniform float uMovieEnabled,uMovieDetail,uMovieTexture,uMovieGrainProtect;
uniform float uMovieSkinProtect,uMovieHalo,uMovieChromaGuard,uMovieSharpenCeiling;
uniform float uMovieStructureFloor,uMovieTextureCeiling,uMovieFaceRecovery;
varying vec2 vTexSamplingCoord;
${PictureNoise.GLSL}float luma709(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}
vec2 chromaRG(vec3 c){float y=luma709(c);return vec2(c.r-y,c.b-y);}
vec3 fromLumaChroma(float y,vec2 c){
  float r=y+c.x,b=y+c.y;
  float g=(y-0.2126*r-0.0722*b)/0.7152;
  return vec3(r,g,b);
}
float skinMask(vec3 c){
 float mxc=max(c.r,max(c.g,c.b)),mnc=min(c.r,min(c.g,c.b));
 float chroma=mxc-mnc,redMax=step(c.g,c.r)*step(c.b,c.r);
 float hueT=(c.g-c.b)/max(chroma,0.0001);
 return redMax*smoothstep(0.10,0.28,hueT)*(1.0-smoothstep(0.62,0.90,hueT))
  *smoothstep(0.05,0.14,chroma)*(1.0-smoothstep(0.50,0.70,chroma));
}

// Clamp every filter tap to texel centers within its source eye. Linear
// sampling exactly on the packed seam would otherwise blend unrelated pixels.
vec2 eyeOrigin;
vec2 eyeSize;
vec4 eyeSample(vec2 tap) {
 return texture2D(uTexSampler,clamp(tap,eyeOrigin+0.5*uTexel,eyeOrigin+eyeSize-0.5*uTexel));
}
// Catmull-Rom across the row, inside this eye only and never beyond the two nearest pixels, so
// it adds neither ringing nor a leak from the other eye. On exact pixels it returns the pixel.
vec3 cubicX(vec2 uv){
 float x=uv.x/uTexel.x-0.5,f=fract(x),c=(floor(x)+0.5)*uTexel.x;
 vec3 a=eyeSample(vec2(c-uTexel.x,uv.y)).rgb,b=eyeSample(vec2(c,uv.y)).rgb;
 vec3 d=eyeSample(vec2(c+uTexel.x,uv.y)).rgb,e=eyeSample(vec2(c+2.0*uTexel.x,uv.y)).rgb;
 return clamp(b+0.5*f*(d-a+f*(2.0*a-5.0*b+4.0*d-e+f*(3.0*(b-d)+e-a))),min(b,d),max(b,d));
}
// Two opposite soft reads for clarity: brightness times weight, and weight. The step is worked out from
// fixed numbers only and ends on pixel corners, so one read averages four pixels and both eyes match exactly.
vec2 around(vec2 uv,float y0,vec2 o,vec2 row){
 vec2 s=sign(o)*(floor(abs(o)*row+0.01)+0.5)*uTexel;
 vec2 q=vec2(luma709(eyeSample(uv+s).rgb),luma709(eyeSample(uv-s).rgb)),t=(q-y0)*10.0,g=1.0/(1.0+t*t);
 return vec2(dot(q,g),g.x+g.y);
}
void main(){
 eyeSize = uLayout<0.5 ? vec2(1.0) : (uLayout<1.5 ? vec2(0.5,1.0) : vec2(1.0,0.5));
 vec2 eyeUv=fract(vTexSamplingCoord/eyeSize);
 eyeOrigin=floor(vTexSamplingCoord/eyeSize)*eyeSize;
 if(uLayout>0.5 && uLayout<1.5 && uViewport.x>0.0){
   eyeUv=(eyeUv-0.5-uViewport.zw)/uViewport.xy+0.5;
   if(any(lessThan(eyeUv,vec2(0.0))) || any(greaterThan(eyeUv,vec2(1.0)))){
     gl_FragColor=vec4(0.,0.,0.,1.); return;
   }
 }
 if(uSwap>0.5) eyeOrigin.x=0.5-eyeOrigin.x;
 vec2 eyePixel=floor(eyeUv*eyeSize/uTexel)+0.5;
 // Top/bottom runs at source size: sample exact pixels. Native side by side is scaled to the
 // glasses here, so it keeps its true position and is resampled (snapping doubled columns).
 bool scaled=uLayout>0.5 && uLayout<1.5;
 if(uLayout>1.5) eyeUv=eyePixel*uTexel/eyeSize;
 vec2 uv=eyeOrigin+eyeUv*eyeSize; vec3 e0=scaled?cubicX(uv):eyeSample(uv).rgb;
 if(uAmount<=0.002){gl_FragColor=vec4(e0,1.0);return;} vec3 e=e0;

 // One noise value per pixel of this eye, so both eyes of a 3D film get the same grain.
 float noise=noise01(eyePixel);

 // PRISM-05 noise reduction: averages the eight neighbours that look alike, so lines stay sharp.
 // Off unless a look or the viewer asks (tools/prism/restore_bench.py: it helps drawn pictures only).
 if(uDenoise>0.01){
  float s=mix(0.008,0.035,uDenoise),k=1.0/(6.0*s*s),n=1.0; vec3 sum=e0;
  for(int i=0;i<9;i++){
   if(i==4) continue;
   vec2 o=vec2(mod(float(i),3.0),floor(float(i)/3.0))-1.0;
   vec3 q=eyeSample(uv+o*uTexel).rgb,d=q-e0;
   float w=exp(-dot(o,o)/6.0-dot(d,d)*k); sum+=q*w; n+=w;
  }
  e=sum/n;
 }

 // The four neighbours, read once for every stage below.
 vec3 nL=eyeSample(uv-vec2(uTexel.x,0.0)).rgb,nR=eyeSample(uv+vec2(uTexel.x,0.0)).rgb;
 vec3 nT=eyeSample(uv-vec2(0.0,uTexel.y)).rgb,nB=eyeSample(uv+vec2(0.0,uTexel.y)).rgb;

 // P3 edge-aware gradient repair.
 if(uDeband>0.01){
  float radiusPx=1.5+3.2*uDeband+0.8*(noise-0.5);
  vec2 dx=vec2(radiusPx*uTexel.x,0.0),dy=vec2(0.0,radiusPx*uTexel.y);
  vec3 l=eyeSample(uv-dx).rgb,r=eyeSample(uv+dx).rgb;
  vec3 t=eyeSample(uv-dy).rgb,b=eyeSample(uv+dy).rgb;
  float y0=luma709(e0),yl=luma709(l),yr=luma709(r),yt=luma709(t),yb=luma709(b);
  float gh=abs(yr-yl),gv=abs(yb-yt),wh=1.0/(0.001+gh),wv=1.0/(0.001+gv);
  float ws=wh+wv; wh/=ws; wv/=ws;
  vec3 directional=((l+e0+r)/3.0)*wh+((t+e0+b)/3.0)*wv;
  float lr=max(max(abs(yl-y0),abs(yr-y0)),max(abs(yt-y0),abs(yb-y0)));
  vec2 c0=chromaRG(e0);
  float cr=max(max(length(chromaRG(l)-c0),length(chromaRG(r)-c0)),
               max(length(chromaRG(t)-c0),length(chromaRG(b)-c0)));
  float lap=abs((yl+yr+yt+yb)*0.25-y0);
  float lf=1.0-smoothstep(mix(0.006,0.020,uDeband)*0.55,mix(0.006,0.020,uDeband),lr);
  float cf=1.0-smoothstep(mix(0.008,0.026,uDeband)*0.55,mix(0.008,0.026,uDeband),cr);
  float ds=1.0-smoothstep(mix(0.0025,0.009,uDeband)*0.5,mix(0.0025,0.009,uDeband),lap);
  e=mix(e,directional,lf*cf*ds*mix(0.18,0.62,uDeband)*uRepairScale);
 }

 // P3 chroma reconstruction.
 if(uDeband>0.01){
  float yc=luma709(e);
  float yl=luma709(nL),yr=luma709(nR),yt=luma709(nT),yb=luma709(nB);
  float lumaEdge=max(abs(yr-yl),abs(yb-yt));
  vec2 cc=chromaRG(e),cL=chromaRG(nL),cR=chromaRG(nR),cT=chromaRG(nT),cB=chromaRG(nB);
  float chromaEdge=max(length(cR-cL),length(cB-cT));
  float smoothLuma=1.0-smoothstep(0.012,0.040,lumaEdge);
  float safeChroma=1.0-smoothstep(0.025,0.075,chromaEdge);
  vec2 avgC=(cc*2.0+cL+cR+cT+cB)/6.0;
  float reconstruct=smoothLuma*safeChroma*mix(0.04,0.24,uDeband)*uChromaScale;
  vec2 repairedC=mix(cc,avgC,reconstruct);
  e=clamp(fromLumaChroma(yc,repairedC),0.0,1.0);
 }

 // P4/P5 Anime + Animation line/reconstruction engine.
 if(uAnimeEnabled>0.5){
  vec3 aTL=eyeSample(uv-vec2(uTexel.x,uTexel.y)).rgb;
  vec3 aTR=eyeSample(uv+vec2(uTexel.x,-uTexel.y)).rgb;
  vec3 aBL=eyeSample(uv+vec2(-uTexel.x,uTexel.y)).rgb;
  vec3 aBR=eyeSample(uv+vec2(uTexel.x,uTexel.y)).rgb;

  float ac=luma709(e);
  float al=luma709(nL),ar=luma709(nR),at=luma709(nT),ab=luma709(nB);
  float atl=luma709(aTL),atr=luma709(aTR),abl=luma709(aBL),abr=luma709(aBR);
  float axisEdge=max(abs(ar-al),abs(ab-at));
  float diagEdge=max(abs(abr-atl),abs(abl-atr));
  float edge=max(axisEdge,diagEdge);

  float localMin=min(min(min(al,ar),min(at,ab)),min(min(atl,atr),min(abl,abr)));
  float localMax=max(max(max(al,ar),max(at,ab)),max(max(atl,atr),max(abl,abr)));
  float span=localMax-localMin;

  float lineMask=smoothstep(0.035,0.12,edge);
  float flatMask=1.0-smoothstep(0.018,0.060,span);
  float hardEdgeGuard=1.0-smoothstep(uAnimeHalo,1.0,span);

  float neighbourY=(al+ar+at+ab)*0.20+(atl+atr+abl+abr)*0.05;
  float lineDelta=ac-neighbourY;
  float safeLine=lineMask*(1.0-flatMask*uAnimeFlat)*hardEdgeGuard;
  float targetY=clamp(ac+lineDelta*uAnimeLine*safeLine,localMin,localMax);
  e=clamp(fromLumaChroma(targetY,chromaRG(e)),0.0,1.0);

  float hDiff=abs(al-ar),vDiff=abs(at-ab);
  float d1Diff=abs(atl-abr),d2Diff=abs(atr-abl);
  float axisMin=min(hDiff,vDiff),diagMin=min(d1Diff,d2Diff);
  float axisWeight=1.0/(0.002+axisMin);
  float diagWeight=uAnimeDiagonal/(0.002+diagMin);
  float norm=axisWeight+diagWeight;
  float axisY=mix((al+ar)*0.5,(at+ab)*0.5,step(vDiff,hDiff));
  float diagY=mix((atl+abr)*0.5,(atr+abl)*0.5,step(d2Diff,d1Diff));
  float reconstructedY=(axisY*axisWeight+diagY*diagWeight)/max(norm,0.0001);

  vec2 cL=chromaRG(nL),cR=chromaRG(nR),cT=chromaRG(nT),cB=chromaRG(nB);
  float colourBoundary=max(length(cR-cL),length(cB-cT));
  float colourSafe=1.0-smoothstep(0.020,uAnimeChromaGuard*0.10,colourBoundary);
  float reconstructionMask=lineMask*(1.0-flatMask*uAnimeFlat)*hardEdgeGuard*colourSafe;
  float rebuiltY=mix(luma709(e),reconstructedY,uAnimeReconstruct*reconstructionMask);
  rebuiltY=clamp(rebuiltY,localMin,localMax);
  e=clamp(fromLumaChroma(rebuiltY,chromaRG(e)),0.0,1.0);
 }

 // P6-S2 Movie Engine. Conservative live-action detail recovery in the same GPU pass.
 // Texture/grain, skin, chroma boundaries and already-hard edges suppress recovery.
 if(uMovieEnabled>0.5 && uMovieDetail>0.001){
  float mc=luma709(e),ml=luma709(nL),mr=luma709(nR),mt=luma709(nT),mb=luma709(nB);
  float localMin=min(mc,min(min(ml,mr),min(mt,mb)));
  float localMax=max(mc,max(max(ml,mr),max(mt,mb)));
  float span=localMax-localMin;
  float lap=abs(mc-(ml+mr+mt+mb)*0.25);

  vec2 cc=chromaRG(e);
  float chromaEdge=max(length(chromaRG(nR)-chromaRG(nL)),
                       length(chromaRG(nB)-chromaRG(nT)));
  // S3 structure/texture discriminator: recover coherent detail, not flat fields or grain.
  float structure=smoothstep(uMovieStructureFloor,uMovieStructureFloor*2.4,span);
  float textureLimit=max(uMovieStructureFloor*2.6,uMovieTextureCeiling*uMovieTexture);
  float textureSafe=1.0-smoothstep(textureLimit*0.72,textureLimit,lap);
  float grainLimit=max(uMovieStructureFloor*3.0,uMovieTextureCeiling*uMovieGrainProtect);
  float grainSafe=1.0-smoothstep(grainLimit*0.72,grainLimit,span);
  float haloSafe=1.0-smoothstep(0.045,0.16*uMovieHalo,span);
  float chromaSafe=1.0-smoothstep(0.018,0.090*uMovieChromaGuard,chromaEdge);
  float skin=skinMask(e);
  float faceSafe=clamp(1.0-skin*uMovieSkinProtect+skin*uMovieFaceRecovery,0.0,1.0);
  float recoveryMask=structure*textureSafe*grainSafe*haloSafe*chromaSafe*faceSafe;

  float neighbourY=(ml+mr+mt+mb)*0.25;
  float recoveredY=clamp(mc+(mc-neighbourY)*uMovieDetail*recoveryMask,localMin,localMax);
  e=clamp(fromLumaChroma(recoveredY,cc),0.0,1.0);
 }

 // CAS-style adaptive sharpen. Film keeps protection, but the ceiling preserves a meaningful user-visible range.
 vec3 mn=min(min(min(nL,e),min(nR,nT)),nB),mx=max(max(max(nL,e),max(nR,nT)),nB);
 vec3 amp=sqrt(clamp(min(mn,1.0-mx)/max(mx,vec3(0.0001)),0.0,1.0));
 float localSpan=max(max(mx.r-mn.r,mx.g-mn.g),mx.b-mn.b);
 float edgeGuard=1.0-smoothstep(uSharpenGuard,1.0,localSpan);
 float effectiveSharpen=uSharpen;
 if(uMovieEnabled>0.5) effectiveSharpen=min(effectiveSharpen,uMovieSharpenCeiling);
 // The divisor below is 1+4w. The old end point (4.0) made it zero in flat, darker areas, so Anime
 // at full Sharpness turned them black. Unchanged up to 80%, then a gentler climb to 4.8.
 float sharp=effectiveSharpen*edgeGuard;
 float peak=-1.0/max(9.0-5.0*sharp,5.8-sharp); vec3 w=amp*peak;
 vec3 col=clamp((nT*w+nL*w+nR*w+nB*w+e)/(1.0+4.0*w),0.0,1.0);
 // PRISM-05: Film keeps CAS inside the local range, so edges gain contrast without a halo and
 // grain is amplified about half as much (harness: overshoot 0.067 -> 0, grain gain 2.41 -> 1.13).
 // Anime and Animation keep the unbounded form, which deepens one-pixel lines.
 if(uMovieEnabled>0.5) col=clamp(col,mn,mx);

 // PRISM-10 clarity: contrast of medium-sized detail (about 3 to 10 screen rows), where the eye is
 // most sensitive on the glasses. Sharpening works on single pixels, which are near the limit of sight.
 // The surroundings are averaged from twelve soft reads that leave out what lies across a strong
 // edge, so an edge gets no halo. Noise-sized differences, faces, black and white are held back.
 if(uClarity>0.001){
  // One screen row, in this pass's own pixels.
  vec2 row=eyeSize*vec2(0.5625,1.0)/(1080.0*max(uViewport.xy,vec2(0.1))*uTexel);
  float y0=luma709(e0); vec2 sum=vec2(y0,1.0);
  sum+=around(uv,y0,vec2(3.0,0.0),row)+around(uv,y0,vec2(1.5,2.6),row)+around(uv,y0,vec2(1.5,-2.6),row);
  sum+=0.6*(around(uv,y0,vec2(0.0,7.0),row)+around(uv,y0,vec2(6.1,3.5),row)+around(uv,y0,vec2(6.1,-3.5),row));
  float d=y0-sum.x/sum.y,s=abs(d),y=luma709(col);
  float keep=smoothstep(0.002,0.010,s)/(1.0+s*s*150.0);
  float room=smoothstep(0.02,0.12,y)*(1.0-smoothstep(0.80,0.98,y));
  float up=clamp(d*uClarity*keep*room*(1.0-0.6*skinMask(e0)),-0.10,0.10);
  col=clamp(col*(1.0+up/max(y,0.05)),0.0,1.0);
 }

 float lum=luma709(col),mxc=max(col.r,max(col.g,col.b)),mnc=min(col.r,min(col.g,col.b));
 float chroma=mxc-mnc,skin=skinMask(col);
 float vib=uColour*(1.0-chroma)*(1.0-0.75*skin);
 col=clamp(mix(vec3(lum),col,1.0+1.6*vib),0.0,1.0);

 // PRISM-06 light and colour. Every curve keeps black black and white white and never folds back.
 if(uToneOn>0.5){
  float y=luma709(col); vec3 c=mix(vec3(y),col,1.0+(uHue.x>0.0?0.6:1.0)*uHue.x);
  c*=vec3(1.0+0.12*uHue.y,1.0-0.10*uHue.z,1.0-0.12*uHue.y);
  c*=y/max(luma709(c),0.0001);
  float t=y+0.6*uLight.x*y*(1.0-y);
  t+=0.7*uLight.y*t*(1.0-t)*(2.0*t-1.0);
  t+=0.8*uLight.z*t*(1.0-t)*(1.0-t)*(1.0-t);
  t+=0.8*uLight.w*(1.0-t)*t*t*t;
  col=clamp(c*(t/max(y,0.0001)),0.0,1.0);
 }

 float lo=luma709(col);
 float n=triangular(noise);
 float mask=smoothstep(0.03,0.12,lo)*(1.0-0.5*smoothstep(0.85,1.0,lo));
 col+=n*(max(uDeband,uToneOn)*(0.85/255.0)+uGrain*0.035)*mask;

 vec3 outc=mix(e0,clamp(col,0.0,1.0),uAmount);
 if(uSplit>0.0){float sx=eyeUv.x;if(sx>uSplit)outc=e0;}
 gl_FragColor=vec4(outc,1.0);
}"""
    }
}
