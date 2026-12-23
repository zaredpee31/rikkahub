package me.rerere.rikkahub.companion

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.R
import kotlin.math.*

// Draw an inset bevel from the difference between two shifted glyph masks.
private fun cutType(t: String, face: Typeface, w: Int, h: Int, px: Float): Bitmap {
    val out = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface=face; textSize=px; isSubpixelText=true }
    val s = TextUtils.ellipsize(t,p,(w-4).coerceAtLeast(1).toFloat(),TextUtils.TruncateAt.END).toString()
    val x=(w-p.measureText(s))/2f; val y=(h-p.ascent()-p.descent())/2f
    val dy=max(1f,px*.045f); val dx=dy*.65f
    fun stamp(color:Int, a:Float=0f,b:Float=0f) { p.color=color; c.drawText(s,x+a,y+b,p) }
    stamp(0xfffff8dd.toInt(),dx,dy)
    stamp(0xffbb996b.toInt())
    fun rim(color:Int, sign:Float) {
        val layer=c.saveLayer(0f,0f,w.toFloat(),h.toFloat(),null)
        stamp(color);p.xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        stamp(0xff000000.toInt(),sign*dx,sign*dy);p.xfermode=null;c.restoreToCount(layer)
    }
    rim(0x99ffe7b5.toInt(),-1f);rim(0xff684020.toInt(),1f)
    return out
}

@Composable
fun WoodLetters(label:String, sizeDp:Float, modifier:Modifier=Modifier, latin:Boolean=false) {
    val resources=LocalContext.current.resources
    val font=remember(resources,latin) { resources.getFont(if(latin) R.font.bear_huninn else R.font.bear_kuaile) }
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val w=constraints.maxWidth.coerceIn(1,4096); val h=constraints.maxHeight.coerceIn(1,512)
        val px=with(androidx.compose.ui.platform.LocalDensity.current){sizeDp.dp.toPx()}
        val pic=remember(label,w,h,px,font){cutType(label,font,w,h,px).asImageBitmap()}
        Image(pic,label,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
    }
}

fun Modifier.bakeryBase(): Modifier = padding(bottom=3.dp).drawBehind {
    val y=size.width*.095f;val cr=CornerRadius(13.dp.toPx());val h=(size.height-y).coerceAtLeast(1f)
    drawRoundRect(BearOatDeep,Offset(0f,y+2.dp.toPx()),Size(size.width,h),cr)
    drawRoundRect(BearCream, Offset(0f,y), Size(size.width,h), cr)
    drawRoundRect(BearLine, Offset(0f,y), Size(size.width,h), cr, style=Stroke(.85.dp.toPx()))
    val pad = 3.dp.toPx()
    drawRoundRect(BearMilk, Offset(pad,y+pad), Size(size.width-pad*2,h-pad*2),
        CornerRadius(10.dp.toPx()), style=Stroke(1.dp.toPx()))
    val shelf = size.width * .204f
    val u = size.width / 360f
    val top = y / u
    val depth = (shelf - y) / u
    withTransform({ scale(u, u, Offset.Zero) }) {
        // Use the same maple face and grain as the header, with a shallower lower lip.
        drawRoundRect(Color(0xFFF9E3BD), Offset(.5f, top+.5f), Size(359f,depth-.5f), CornerRadius(12f))
        drawRect(Color(0xFFF9E3BD), Offset(.5f,top+12f), Size(359f,depth-12f))
        drawRoundRect(BearCream, Offset(3f,top+3f), Size(354f,depth-4f), CornerRadius(9f), style=Stroke(.75f))
        for (row in 0..8) {
            val z = top + 6f + row * 3.4f
            val grain = androidx.compose.ui.graphics.Path().apply {
                for (col in 0..10) {
                    val x = 7f + col * 31f + (row * 13 + col * 7) % 6
                    val bend = if (col % 2 == 0) 2f else -2f
                    moveTo(x,z); cubicTo(x+10f,z-bend,x+18f,z+bend,x+27f,z)
                }
            }
            drawPath(grain, if (row%2==0) Color(0xFFEAC99D) else Color(0xFFFFEFD5), style=Stroke(.4f))
        }
        for (i in 0..2) {
            val z = top + depth - 1f + i*.65f
            drawLine(when(i) { 0 -> BearCream; 1 -> BearOatDeep; else -> BearCaramel },
                Offset(3f,z), Offset(357f,z), .75f)
        }
        bearPaw(Offset(51f,top+depth+5.5f),3.3f,BearCaramel)
        bearPaw(Offset(308f,size.height/u-7f),3.3f,BearCaramel)
    }
}.padding(bottom=6.dp)

@Composable
fun BearTray(owner:String,pill:(()->Unit)?,mic:(()->Unit)?,typing:Boolean,stickers:(()->Unit)?,share:((String,String)->Unit)?) {
    var book by remember { mutableStateOf(false) }
    if (book) PocketDialog { book=false }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1202f/246f)) {
        val u=maxWidth/1202f
        Image(painterResource(R.drawable.bear_pocket_shelf),null,Modifier.fillMaxWidth().height(u*206f),contentScale=ContentScale.FillBounds)
        @Composable fun plate(x:Float,label:String,action:(()->Unit)?) {
            Box(Modifier.offset(x=u*(x-76f)).width(u*152f).fillMaxHeight().clickable(enabled=action!=null,onClickLabel=label){action?.invoke()}) {
                WoodLetters(label,30f*u.value,Modifier.offset(y=u*166f).fillMaxWidth().height(u*46f))
            }
        }
        plate(118f,"药盒",pill);plate(278f,if(typing) "打字" else "语音",mic);plate(436f,"表情",stickers)
        plate(594f,"手帐"){ book=true }
        if (PocketBadge.unread) PocketNew(Modifier.offset(x=u*612f,y=u*37f).width(u*79f).height(u*40f))
        Box(Modifier.align(Alignment.TopEnd).width(u*520f).fillMaxHeight()) { TogetherMusicPanel(owner,share) }
    }
}

@Composable
fun BearDeck(active:Boolean,song:TogetherSong?,state:TogetherState,open:()->Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u=maxWidth/520f
        Box(Modifier.width(u*250f).fillMaxHeight().clickable(onClickLabel="展开一起听",onClick=open)) {
            WoodLetters(song?.name?.ifBlank { "一起听" } ?: "一起听",36f*u.value,Modifier.offset(x=u*15f,y=u*156f).width(u*206f).height(u*60f))
        }
        for (i in -1..1) {
            val label=when(i){-1->"上一首";1->"下一首";else->if(state.playing || state.loading) "暂停" else "播放"}
            Canvas(Modifier.offset(x=u*(339f+i*76f),y=u*106f).size(u*75f,u*130f).clickable(onClickLabel=label){
                if(!active || state.songs.isEmpty()) open() else if(i==0) TogetherMusic.toggle() else TogetherMusic.next(i)
            }) {
                val k=size.width/75f
                if(i==0) drawCircle(BearCream,30*k)
                if(i==0 && active && (state.playing || state.loading)) {
                    for(j in listOf(-1,1)) drawLine(BearInk,center+Offset(j*6*k,-11*k),center+Offset(j*6*k,11*k),6*k)
                } else {
                    val dir=if(i<0) -1f else 1f;val r=if(i==0) 13*k else 10*k
                    val path=androidx.compose.ui.graphics.Path().apply {
                        moveTo(center.x-dir*r*.75f,center.y-r);lineTo(center.x+dir*r*.8f,center.y);lineTo(center.x-dir*r*.75f,center.y+r);close()
                    };drawPath(path,BearInk)
                    if(i!=0) drawLine(BearInk,center+Offset(dir*r, -r),center+Offset(dir*r,r),3*k)
                }
            }
        }
    }
}
