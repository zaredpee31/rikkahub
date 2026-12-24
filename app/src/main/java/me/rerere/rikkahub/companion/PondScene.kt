package me.rerere.rikkahub.companion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*
import me.rerere.rikkahub.R
import kotlin.math.*

@Composable
internal fun PondArt(name: String, atlas: ImageBitmap, modifier: Modifier) {
    val row = pondRows[name] ?: return
    Canvas(modifier) {
        drawImage(atlas, IntOffset(0, row * 36), IntSize(50,36), IntOffset.Zero,
            IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.None)
    }
}

private data class Inhabitant(val name: String, val x: Int, val y: Int, val w: Int, val range: Int = 0)
private fun forView(s: JsonObject, view: Int): List<Inhabitant> = buildList {
    val pop = s.population()
    fun n(key: String) = pop[key] ?: 0
    if (view == 0) {
        val fish = listOf("鲫鱼","鲤鱼","草鱼","鳑鲏","泥鳅","蝌蚪","淡水虾","蜻蜓幼虫","孑孓")
        val shoal = (0..9).flatMap { j -> fish.filter { n(it) > j } }.take(10)
        shoal.forEachIndexed { i, name ->
            val w = when (name) { "鲤鱼","草鱼" -> 38; "鲫鱼","泥鳅" -> 32; "鳑鲏" -> 28; "孑孓" -> 11; else -> 21 }
            val y = when (name) { "泥鳅","淡水虾" -> 144 - i%3*6; "孑孓" -> 63; else -> 72+i%5*16+(i/5)*6 }
            add(Inhabitant(name, if (shoal.size<=5) 123 else 84+(i/5)*78, y, w, if (shoal.size<=5) 64 else 37))
        }
        listOf("田螺","河蚌","水蚯蚓").forEachIndexed { j,name ->
            repeat(n(name).coerceIn(0,4)) { i -> add(Inhabitant(name,44+52*i+13*j,152+i%2*4-j*2,19)) }
        }
        repeat(n("水藻").coerceIn(0,12)) { i ->
            val x=if(i%2==0) 32+i*3 else 214-i*3
            val w=if(i<4) 55 else 35
            add(Inhabitant("水藻",x,162-w/4,w))
        }
    } else if (view == 1) {
        listOf("青蛙","水黾","睡莲").forEachIndexed { i,name ->
            repeat(n(name).coerceIn(0,3)) { j -> add(Inhabitant(name,54+j*68+i*6,94+36*i,if(i==2) 44 else 30)) }
        }
        if(s.obj("ambient").num("蜻蜓成虫")>0) add(Inhabitant("蜻蜓成虫",128,47,32,72))
        if(s.obj("ambient").num("蚊子")>0) add(Inhabitant("蚊子",63,56,14,18))
    } else {
        if(n("田鼠")>0) add(Inhabitant("田鼠",194,165,32))
        if(n("蟾蜍")>0) add(Inhabitant("蟾蜍",46,159,28))
    }
    repeat(n("芦苇").coerceIn(0,8)) { i ->
        val w=if(view==0) 31 else 48
        add(Inhabitant("芦苇",if(i%2==0) 32+i*4 else 217-i*4,listOf(40,67,116)[view]-i%3*3,w))
    }
    repeat(n("浮萍").coerceIn(0,26)) { i ->
        val x=if(i%2==0) 26+i*2 else 221-i*2
        add(Inhabitant("浮萍", x,when(view){0->49+i%3;1->84+i*31%114;else->119+i*13%19},if(view==1) 22 else 14))
    }
    s.rowsP("settlers").forEachIndexed { i, resident ->
        val name=resident.strP("species")
        val target=when(name){"螃蟹"->0;"野鸭","水蛇","流浪乌龟"->1;else->2}
        if(target==view && resident.strP("status")!="冬眠中") add(Inhabitant(name,45+i%4*52,when(view){0->148;1->108+i/4*54;else->117+i/4*18},if(resident.strP("status")=="幼体") 24 else 41))
    }
    val guest=s.strP("present_visitor")
    if(view==2 && guest in pondRows) add(Inhabitant(guest,96,116,67))
    val flags=s.rowsText("available_human_actions")
    if(view==1 && "expel_turtle" in flags) add(Inhabitant("巴西龟",130,124,43))
    if(view==1 && s.obj("disasters")["water_hyacinth_cover"]?.jsonPrimitive?.doubleOrNull!=null) add(Inhabitant("水葫芦",93,110,53))
    if(view==0 && s.obj("flags").obj("apple_snail").strP("status") in listOf("active","clearing")) add(Inhabitant("福寿螺",130,153,25))
}

@Composable
internal fun PondScene(s: JsonObject, view: Int, atlas: ImageBitmap, play: Boolean) {
    val stage=ImageBitmap.imageResource(when(view){0->R.drawable.pond_tank;1->R.drawable.pond_top;else->R.drawable.pond_bank})
    val glass=ImageBitmap.imageResource(R.drawable.pond_glass)
    val actors=remember(s,view){forView(s,view)}
    val pop=remember(s){s.population()}
    val weather=s.strP("weather")
    val life by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val frame=remember { mutableIntStateOf(0) }
    LaunchedEffect(life,play) {
        while(play && life.isAtLeast(Lifecycle.State.RESUMED)) {
            delay(100);frame.intValue=(frame.intValue+1)%192
        }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(246f/209f)) {
        val tick=frame.intValue
        val t=tick*Math.PI.toFloat()/48f
        val u=size.width/246f
        fun pos(x:Float,y:Float)=Offset(x*u,y*u)
        val bounds=IntSize(size.width.roundToInt(),size.height.roundToInt())
        drawImage(image=stage,srcOffset=IntOffset.Zero,srcSize=IntSize(stage.width,stage.height),dstOffset=IntOffset.Zero,dstSize=bounds,filterQuality=FilterQuality.None)
        if(view==0){
            repeat((pop["水蚤"]?:0).coerceIn(0,55)) { j ->
                drawCircle(Color(0xBFFFF2E3),.66f*u,pos(25f+j*47%196+sin(t+j),62f+j*29%86+cos(2*t+j)))
            }
            repeat(17){ j ->
                val x=37f+j*47%172+sin(t*2+j)*2
                val y=155f-(tick+j*33)%96
                drawCircle(Color(0xC0FFFFFF),u*(1+j%3),pos(x,y),style=Stroke(u*.65f))
            }
        } else {
            val rain=weather.contains("雨")
            if(rain) repeat(45){i ->
                val y=(tick*4+i*23)%209f
                val x=i*53%246-y/12
                drawLine(Color(0x8CFFFFFF),pos(x,y),pos(x+1,y-5),u*.75f)
            }
            repeat(13){i->
                val x=20f+i*47%206
                val y=if(view==1) 78f+i*17%116 else 118f+i*17%22
                val c=pos(x,y)
                if(rain) scale(1f,.3f,c){drawCircle(Color.White.copy(alpha=.7f*(1f-(tick+i*7)%24/24f)),(tick+i*7)%24*u*.46f,c,style=Stroke(u*1.15f))}
                else drawLine(Color(0x90FFFFFF),c,pos(x+7f+4f*sin(t+i),y),u)
            }
        }
        actors.forEachIndexed { i,a ->
            val row=pondRows[a.name] ?: return@forEachIndexed
            val rad=t+i*2.22f
            val x=a.x+sin(rad)*a.range
            val y=a.y+(if(a.range!=0) sin(2*rad)*2 else sin(rad)*.7f)
            val w=a.w*u;val h=w*.72f
            val flip=if(a.range==0) 1f else (cos(rad)*4).coerceIn(-1f,1f).let { if(it<0) min(-.45f,it) else max(.45f,it) }
            scale(flip,1f,pos(x,y)){
                drawImage(atlas,IntOffset(((tick/2+i)%8)*50,row*36),IntSize(50,36),
                    IntOffset((x*u-w/2).roundToInt(),(y*u-h/2).roundToInt()),IntSize(w.roundToInt(),h.roundToInt()),filterQuality=FilterQuality.None)
            }
        }
        if(view==0) drawImage(image=glass,srcOffset=IntOffset.Zero,srcSize=IntSize(glass.width,glass.height),dstOffset=IntOffset.Zero,dstSize=bounds,filterQuality=FilterQuality.None)
    }
}
