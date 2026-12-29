package com.sole.cinevault.glasses.stereo
import java.util.Locale
internal object StereoPlaybackDetector {
 private val sbsTokens=setOf("sbs","hsbs","fsbs","sidebyside")
 private val tbTokens=setOf("tab","htab","ftab","hou","fou","topbottom","overunder")
 // Markers are matched as whole words, so "House", "Stable" or "Mountain" never look like 3D.
 private fun tokens(text:String):List<String> = text.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter(String::isNotEmpty)
 private fun hasPair(t:List<String>,a:String,b:String)=t.zipWithNext().any{it.first==a&&it.second==b}
 private fun isSbs(t:List<String>)=t.any(sbsTokens::contains)||(hasPair(t,"side","by")&&t.windowed(3).any{it==listOf("side","by","side")})
 private fun isTb(t:List<String>)=t.any(tbTokens::contains)||hasPair(t,"top","bottom")||hasPair(t,"over","under")||
  t.zipWithNext().any{it.second=="ou"&&it.first in setOf("3d","half","full","h","f")}
 /** True when a file name says the film is 3D: a layout marker or a plain "3D" word. Used for library badges. */
 fun looksStereo(fileName:String):Boolean { val t=tokens(fileName); return isSbs(t)||isTb(t)||"3d" in t }
 fun detect(fileName:String,path:String=fileName,width:Int?=null,height:Int?=null):StereoPlaybackDecision {
  val t=tokens("$fileName $path"); val a=isSbs(t); val b=isTb(t)
  if(a&&!b)return decision(StereoPlaybackMode.SIDE_BY_SIDE,width,height,"SBS source marker detected")
  if(b&&!a)return decision(StereoPlaybackMode.TOP_BOTTOM,width,height,"top/bottom source marker detected")
  return StereoPlaybackDecision(StereoPlaybackMode.NORMAL_2D,StereoDetectionConfidence.NONE,if(a&&b)"conflicting stereo source markers; keeping 2D fallback" else "no explicit stereo source marker")
 }
 private fun decision(mode:StereoPlaybackMode,width:Int?,height:Int?,reason:String):StereoPlaybackDecision {
  val valid=width!=null&&height!=null&&width>0&&height>0
  val agrees=valid&&when(mode){StereoPlaybackMode.SIDE_BY_SIDE->width!!>=height!!*2;StereoPlaybackMode.TOP_BOTTOM->height!!>=width!!;StereoPlaybackMode.NORMAL_2D->false}
  return StereoPlaybackDecision(mode,if(agrees)StereoDetectionConfidence.STRONG else StereoDetectionConfidence.WEAK,if(agrees)"$reason; dimensions agree" else reason)
 }
 /**
  * B12-16: the one canonical evidence classification shared by the player, the 3D panel and the
  * library. It never forces an uncertain layout: parent-folder markers and a bare "3D" word only
  * suggest, and the film keeps playing in 2D until the user confirms a layout once for that file.
  * Owner case: "Avengers Endgame.mkv" in a folder containing "3D", 1920x1080 HEVC, no packing
  * marker and no container StereoMode -> UNKNOWN_PACKING (b11 saw only the file name -> plain 2D).
  */
 fun classify(fileName:String,parent:String,width:Int?,height:Int?,declared:StereoPlaybackMode?,confirmed:PackingChoice?):StereoEvidence {
  if(confirmed!=null&&confirmed!=PackingChoice.AUTO) return StereoEvidence(StereoEvidenceKind.CONFIRMED,confirmed.mode,"confirmed for this file")
  if(declared!=null) return StereoEvidence(StereoEvidenceKind.DETECTED,declared,"container stereo signalling")
  val f=tokens(fileName); val p=tokens(parent)
  val fs=isSbs(f); val ft=isTb(f); val ps=isSbs(p); val pt=isTb(p)
  if(fs&&ft) return StereoEvidence(StereoEvidenceKind.CONFLICTING,null,"file name has both side-by-side and top/bottom markers")
  if(fs||ft){
   val d=detect(fileName,fileName,width,height)
   val kind=if(d.confidence==StereoDetectionConfidence.STRONG)StereoEvidenceKind.DETECTED else StereoEvidenceKind.LIKELY
   return StereoEvidence(kind,d.mode,if(kind==StereoEvidenceKind.DETECTED)"file name marker; dimensions agree" else "file name marker")
  }
  if(ps&&pt) return StereoEvidence(StereoEvidenceKind.CONFLICTING,null,"folder has both side-by-side and top/bottom markers")
  if(ps||pt) return StereoEvidence(StereoEvidenceKind.LIKELY,if(ps)StereoPlaybackMode.SIDE_BY_SIDE else StereoPlaybackMode.TOP_BOTTOM,"folder marker only")
  if("3d" in f||"3d" in p) return StereoEvidence(StereoEvidenceKind.UNKNOWN_PACKING,null,"marked 3D without a layout")
  return StereoEvidence(StereoEvidenceKind.ORDINARY_2D,StereoPlaybackMode.NORMAL_2D,"no stereo evidence")
 }
}

internal enum class StereoEvidenceKind(val label:String){
 CONFIRMED("Confirmed 3D"), DETECTED("Detected 3D"), LIKELY("Likely 3D"), UNKNOWN_PACKING("3D · layout unknown"),
 CONFLICTING("Conflicting evidence"), ORDINARY_2D("Ordinary 2D");
 /** True when CineVault should ask the user once instead of guessing. */
 val needsConfirmation get()=this==LIKELY||this==UNKNOWN_PACKING||this==CONFLICTING
}

/** [suggested] is only a suggestion unless [kind] is CONFIRMED or DETECTED. */
internal data class StereoEvidence(val kind:StereoEvidenceKind,val suggested:StereoPlaybackMode?,val reason:String){
 val status get()=kind.label+(suggested?.takeIf{kind!=StereoEvidenceKind.ORDINARY_2D}?.let{" · "+when(it){StereoPlaybackMode.SIDE_BY_SIDE->"side by side";StereoPlaybackMode.TOP_BOTTOM->"top/bottom";StereoPlaybackMode.NORMAL_2D->"2D"}}.orEmpty())
}
