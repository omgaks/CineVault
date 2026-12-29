package com.sole.cinevault.picture

enum class PictureContent(val label: String) { AUTO("Auto"), ANIME("Anime"), ANIMATION("Animation"), FILM("Film") }
enum class PicturePreset(val label: String) { OFF("Off"), NATURAL("Natural"), CINEMA("Cinema"), VIVID("Vivid"), SHARP("Sharp"), CUSTOM("Custom"),
    /** PRISM-06: picks one of the looks for this source; see [PictureLooks.adaptive]. */
    ADAPTIVE("Auto"), RESTORE("Restoration"), COMFORT("Comfort") }

/** PRISM-06: the viewer's own light and colour changes, each -1..1 with 0 neutral. Looks never touch them. */
data class PictureTone(
    val brightness: Float = 0f, val contrast: Float = 0f, val shadows: Float = 0f, val highlights: Float = 0f,
    val saturation: Float = 0f, val warmth: Float = 0f, val tint: Float = 0f,
) {
    val values get() = listOf(brightness, contrast, shadows, highlights, saturation, warmth, tint)
    val neutral get() = values.all { it == 0f }
    operator fun plus(o: PictureTone) = of(values.zip(o.values) { a, b -> a + b }).clamped()
    fun clamped() = of(values.map { it.coerceIn(-1f, 1f) })
    companion object {
        val NEUTRAL = PictureTone()
        fun of(v: List<Float>) = PictureTone(v[0], v[1], v[2], v[3], v[4], v[5], v[6])
    }
}

/** The Fine Tune sections; each one resets on its own. */
enum class PictureControlGroup(val label: String) { DETAIL("Detail"), CLEANUP("Clean-up"), COLOUR("Colour"), LIGHT("Light") }

data class PictureSettings(
    val preset: PicturePreset = PicturePreset.OFF,
    val content: PictureContent = PictureContent.AUTO,
    val intensity: Float = 0.9f,
    val sharpen: Float = 0.5f,
    val deband: Float = 0.5f,
    val colour: Float = 0.15f,
    val grain: Float = 0f,
    val denoise: Float = 0f,
    val tone: PictureTone = PictureTone.NEUTRAL,
    /** The look Custom started from. In 3D that look's clarity and light stay when a slider is moved. */
    val base: PicturePreset = PicturePreset.NATURAL,
) {
    /** The look whose clarity and light apply, also once a slider has made it Custom. */
    val from get() = if (preset == PicturePreset.CUSTOM || preset == PicturePreset.OFF) base else preset
}

data class PictureShaderParams(
    val amount: Float,
    val sharpen: Float,
    val deband: Float,
    val colour: Float,
    val grain: Float,
    val split: Float = 0f,
    /** Runtime-only resolved content. Not persisted. */
    val content: PictureContent = PictureContent.FILM,
    val denoise: Float = 0f,
    val tone: PictureTone = PictureTone.NEUTRAL,
    /** 3D only, from the look itself; see [PictureStereoLooks]. */
    val clarity: Float = 0f,
    val lookTone: PictureTone = PictureTone.NEUTRAL,
    /** Left out in 3D: it took a tenth of the pass and never changed a pixel by more than one step of 255. */
    val movieDetail: Boolean = true,
) {
    /** The look's light and colour with the viewer's own on top. */
    val light = lookTone + tone
    companion object { val OFF=PictureShaderParams(0f,0f,0f,0f,0f,0f,PictureContent.FILM) }
}

object PictureProfiles {
    /** Strength multiplier while Auto is only falling back safely (uncertain evidence). */
    const val CONSERVATIVE_STRENGTH=0.7f
    data class Tune(val sharpen:Float,val deband:Float,val colour:Float,val grain:Float,val denoise:Float=0f)
    fun tune(preset:PicturePreset,content:PictureContent):Tune {
        val base=when(preset){
            PicturePreset.NATURAL->Tune(.50f,.50f,.15f,0f)
            PicturePreset.CINEMA->Tune(.40f,.60f,.05f,.15f)
            PicturePreset.VIVID->Tune(.50f,.50f,.45f,0f)
            PicturePreset.SHARP->Tune(.90f,.40f,.15f,0f)
            PicturePreset.RESTORE->Tune(.30f,.80f,.10f,0f,.50f)
            // Gentle on purpose. It is not a measured comfort claim.
            PicturePreset.COMFORT->Tune(.20f,.50f,.05f,0f)
            PicturePreset.OFF,PicturePreset.CUSTOM,PicturePreset.ADAPTIVE->Tune(.50f,.50f,.15f,0f)
        }
        return when(content){
            PictureContent.ANIME->Tune(base.sharpen*.85f,(base.deband+.15f).coerceAtMost(1f),(base.colour*1.2f).coerceAtMost(1f),0f,base.denoise)
            PictureContent.ANIMATION->Tune(base.sharpen*.80f,(base.deband+.10f).coerceAtMost(1f),base.colour,0f,base.denoise*.7f)
            PictureContent.FILM,PictureContent.AUTO->base
        }
    }
    fun resolveContent(selected:PictureContent,detected:PictureContent)=if(selected==PictureContent.AUTO)detected else selected
    fun withPreset(settings:PictureSettings,preset:PicturePreset,resolvedContent:PictureContent,
                   adjust:PictureSourceQualityPolicy.Adjust=PictureSourceQualityPolicy.Adjust.NONE,
                   /** The look Auto settled on; only read when [preset] is ADAPTIVE. */
                   adaptive:PicturePreset=PicturePreset.NATURAL,
                   /** The looks for 3D on the glasses, or null for the flat ones. */
                   eye:PictureEyeSource?=null,grain:PictureGrain=PictureGrain.UNKNOWN):PictureSettings =
        settings.copy(preset=preset,base=if(preset==PicturePreset.CUSTOM)settings.from else settings.base).tuned(lookTune(preset,resolvedContent,adjust,adaptive,eye,grain))

    private fun lookTune(preset:PicturePreset,content:PictureContent,adjust:PictureSourceQualityPolicy.Adjust,adaptive:PicturePreset,
                         eye:PictureEyeSource?,grain:PictureGrain)=
        if(eye!=null)PictureStereoLooks.recipe(preset,content,eye,grain).let{Tune(it.sharpen,it.deband,it.colour,0f,it.denoise)}
        else PictureSourceQualityPolicy.apply(tune(if(preset==PicturePreset.ADAPTIVE)adaptive else preset,content),adjust)
    private fun PictureSettings.tuned(x:Tune)=copy(sharpen=x.sharpen,deband=x.deband,colour=x.colour,grain=x.grain,denoise=x.denoise)
    fun toShaderParams(
        settings:PictureSettings,
        comparing:Boolean,
        active:Boolean,
        splitView:Boolean=false,
        splitPosition:Float=.5f,
        detectedContent:PictureContent=PictureContent.FILM,
        /** An uncertain Auto result: same engines, restrained strength. */
        conservative:Boolean=false,
        /** Native 3D on the glasses. Looks add no grain there: the same grain in both eyes would hang at screen depth. */
        stereo:Boolean=false,
        eye:PictureEyeSource?=null,filmGrain:PictureGrain=PictureGrain.UNKNOWN,
        /** The missing columns are being rebuilt before this pass. */
        rebuilt:Boolean=false,
    ):PictureShaderParams {
        if(!active||settings.preset==PicturePreset.OFF)return PictureShaderParams.OFF
        val strength=settings.intensity.coerceIn(0f,1f)*(if(conservative)CONSERVATIVE_STRENGTH else 1f)
        val content=PictureAnimeRoutingPolicy.resolve(settings.content,detectedContent)
        val recipe=eye?.let{PictureStereoLooks.recipe(settings.from,content,it,filmGrain)}
        val film=content==PictureContent.FILM||content==PictureContent.AUTO
        return PictureShaderParams(
            clarity=recipe?.clarity?:0f,lookTone=recipe?.tone?:PictureTone.NEUTRAL,movieDetail=recipe==null,
            amount=if(comparing)0f else strength,
            sharpen=settings.sharpen.coerceIn(0f,1f)*(if(rebuilt&&film)PictureStereoLooks.REBUILT_SHARPEN else 1f),deband=settings.deband.coerceIn(0f,1f),
            colour=settings.colour.coerceIn(0f,1f),
            grain=if(stereo&&settings.preset!=PicturePreset.CUSTOM)0f else settings.grain.coerceIn(0f,1f),
            denoise=settings.denoise.coerceIn(0f,1f),tone=settings.tone.clamped(),
            split=if(splitView&&!comparing)splitPosition.coerceIn(.05f,.95f) else 0f,
            content=content,
        )
    }
    fun resetFineTune(settings:PictureSettings,resolvedContent:PictureContent,fallback:PicturePreset,
                      adjust:PictureSourceQualityPolicy.Adjust=PictureSourceQualityPolicy.Adjust.NONE,
                      adaptive:PicturePreset=PicturePreset.NATURAL,
                      eye:PictureEyeSource?=null,grain:PictureGrain=PictureGrain.UNKNOWN):PictureSettings {
        val preset=when(settings.preset){PicturePreset.OFF->PicturePreset.OFF;PicturePreset.CUSTOM->fallback;else->settings.preset}
        val look=if(preset==PicturePreset.OFF)fallback else preset
        return settings.copy(preset=preset,tone=PictureTone.NEUTRAL)
            .tuned(lookTune(look,resolvedContent,adjust,adaptive,eye,grain))
    }
    /** Puts one Fine Tune section back. Once every slider matches the look again, its name returns too. */
    fun resetGroup(settings:PictureSettings,group:PictureControlGroup,resolvedContent:PictureContent,fallback:PicturePreset,
                   adjust:PictureSourceQualityPolicy.Adjust=PictureSourceQualityPolicy.Adjust.NONE,
                   adaptive:PicturePreset=PicturePreset.NATURAL,
                   eye:PictureEyeSource?=null,grain:PictureGrain=PictureGrain.UNKNOWN):PictureSettings {
        val look=if(settings.preset==PicturePreset.CUSTOM||settings.preset==PicturePreset.OFF)fallback else settings.preset
        val x=lookTune(look,resolvedContent,adjust,adaptive,eye,grain)
        val t=settings.tone
        val next=when(group){
            PictureControlGroup.DETAIL->settings.copy(sharpen=x.sharpen,grain=x.grain)
            PictureControlGroup.CLEANUP->settings.copy(deband=x.deband,denoise=x.denoise)
            PictureControlGroup.COLOUR->settings.copy(colour=x.colour,tone=t.copy(saturation=0f,warmth=0f,tint=0f))
            PictureControlGroup.LIGHT->settings.copy(tone=t.copy(brightness=0f,contrast=0f,shadows=0f,highlights=0f))
        }
        return if(next.preset==PicturePreset.CUSTOM&&next.tuned(x)==next)next.copy(preset=look) else next
    }
    fun resetAll(settings:PictureSettings,detected:PictureContent,
                 adjust:PictureSourceQualityPolicy.Adjust=PictureSourceQualityPolicy.Adjust.NONE,
                 adaptive:PicturePreset=PicturePreset.NATURAL,
                 eye:PictureEyeSource?=null,grain:PictureGrain=PictureGrain.UNKNOWN):PictureSettings {
        val fresh=PictureSettings(preset=if(settings.preset!=PicturePreset.OFF)PicturePreset.ADAPTIVE else PicturePreset.OFF,content=PictureContent.AUTO)
        return resetFineTune(fresh,resolveContent(PictureContent.AUTO,detected),PicturePreset.ADAPTIVE,adjust,adaptive,eye,grain)
    }
}
/** Seven comma-separated values since the first version; eight more only when Fine Tune's
 * newer controls are in use, and one more for a Custom that started from another look than Natural. */
object PictureSettingsCodec {
    fun encode(s:PictureSettings):String {
        val base=listOf(s.preset.name,s.content.name,s.intensity,s.sharpen,s.deband,s.colour,s.grain)
        val from=s.preset==PicturePreset.CUSTOM&&s.base!=PicturePreset.NATURAL
        return (if(s.denoise==0f&&s.tone.neutral&&!from)base else base+s.denoise+s.tone.values+(if(from)listOf(s.base.name) else emptyList())).joinToString(",")
    }
    fun decode(text:String?):PictureSettings? {
        if(text.isNullOrBlank())return null
        val p=text.split(",");if(p.size!=7&&p.size!=15&&p.size!=16)return null
        return try{
            val n=p.drop(2).take(13).map{it.toFloat().also{v->require(v.isFinite())}}
            fun unit(i:Int)=n[i].coerceIn(0f,1f)
            PictureSettings(PicturePreset.valueOf(p[0]),PictureContent.valueOf(p[1]),unit(0),unit(1),unit(2),unit(3),unit(4),
                denoise=if(n.size>5)unit(5) else 0f,
                tone=if(n.size>5)PictureTone.of(n.drop(6)).clamped() else PictureTone.NEUTRAL,
                base=if(p.size==16)PicturePreset.valueOf(p[15]) else PicturePreset.NATURAL)
        }catch(_:IllegalArgumentException){null}
    }
}
