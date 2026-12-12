package com.nexvio.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import org.json.JSONObject
import org.json.JSONArray

private const val SPORTS_ADDON_MANIFEST = "https://sports.highfly.to/469e704d-4b8a-4c6c-8870-272eb916a7bc.409c523aca78153a/manifest.json"

private data class SportsEvent(val id:String,val title:String,val poster:String?,val description:String="")
private data class SportsStream(val name:String,val title:String,val url:String,val headers:Map<String,String>)

private val sportsCatalogues = listOf(
    "sports_live" to "Live Now", "sports_today" to "Today", "sports_football" to "Football",
    "sports_basketball" to "Basketball", "sports_american_football" to "American Football",
    "sports_hockey" to "Hockey", "sports_baseball" to "Baseball", "sports_motor_sports" to "Motor Sports",
    "sports_fight" to "Fight (UFC, Boxing)", "sports_tennis" to "Tennis", "sports_rugby" to "Rugby",
    "sports_golf" to "Golf", "sports_billiards" to "Billiards", "sports_afl" to "AFL",
    "sports_darts" to "Darts", "sports_cricket" to "Cricket", "sports_other" to "Other"
)

private fun sportsAddonBase():String {
    val uri=URI(SPORTS_ADDON_MANIFEST)
    return uri.scheme + "://" + uri.rawAuthority + uri.rawPath.orEmpty().removeSuffix("/manifest.json").trimEnd('/')
}

private suspend fun fetchSportsCatalogue(catalogueId:String):List<SportsEvent> = withContext(Dispatchers.IO) {
    val connection=URL(sportsAddonBase()+"/catalog/sport/"+catalogueId+".json").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout=12000; connection.readTimeout=18000; connection.instanceFollowRedirects=true
        connection.setRequestProperty("Accept","application/json")
        connection.setRequestProperty("User-Agent","Nexvio/1.0 Android")
        val code=connection.responseCode
        if(code !in 200..299) throw IllegalStateException("Sports catalogue returned HTTP "+code+".")
        val body=connection.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
        val metas=JSONObject(body).optJSONArray("metas") ?: JSONArray()
        (0 until metas.length()).mapNotNull { index ->
            val item=metas.optJSONObject(index) ?: return@mapNotNull null
            val id=item.optString("id").trim()
            if(id.isBlank()) return@mapNotNull null
            val title=item.optString("name").ifBlank{item.optString("title")}.ifBlank{"Live sports event"}
            val poster=item.optString("poster").takeIf{it.startsWith("https://")||it.startsWith("http://")}
                ?: item.optString("background").takeIf{it.startsWith("https://")||it.startsWith("http://")}
            SportsEvent(id,title,poster,item.optString("description"))
        }
    } finally { connection.disconnect() }
}

private suspend fun fetchSportsStreams(eventId:String):List<SportsStream> = withContext(Dispatchers.IO) {
    val encoded=java.net.URLEncoder.encode(eventId,"UTF-8")
    val connection=URL(sportsAddonBase()+"/stream/sport/"+encoded+".json").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout=12000; connection.readTimeout=18000; connection.instanceFollowRedirects=true
        connection.setRequestProperty("Accept","application/json")
        connection.setRequestProperty("User-Agent","Nexvio/1.0 Android")
        val code=connection.responseCode
        if(code !in 200..299) throw IllegalStateException("Sports stream request returned HTTP "+code+".")
        val body=connection.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
        val array=JSONObject(body).optJSONArray("streams") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            val item=array.optJSONObject(index) ?: return@mapNotNull null
            val url=item.optString("url").takeIf{it.startsWith("https://")||it.startsWith("http://")}
                ?: item.optString("externalUrl").takeIf{it.startsWith("https://")||it.startsWith("http://")}
                ?: return@mapNotNull null
            val headerJson=item.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")
            val headers=buildMap {
                if(headerJson!=null){val keys=headerJson.keys();while(keys.hasNext()){val key=keys.next();val value=headerJson.optString(key);if(key.isNotBlank()&&value.isNotBlank())put(key,value)}}
            }
            SportsStream(item.optString("name").ifBlank{"Stream "+(index+1)},item.optString("title"),url,headers)
        }
    } finally { connection.disconnect() }
}

@Composable
internal fun SportsScreen(onPlay:(TvChannel)->Unit) {
    var catalogue by remember{mutableStateOf(sportsCatalogues.first())}
    var events by remember{mutableStateOf<List<SportsEvent>>(emptyList())}
    var loading by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var selectedEvent by remember{mutableStateOf<SportsEvent?>(null)}
    var streams by remember{mutableStateOf<List<SportsStream>>(emptyList())}
    var loadingStreams by remember{mutableStateOf(false)}
    var streamError by remember{mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()

    fun load(next:Pair<String,String>) {
        catalogue=next
        scope.launch {
            loading=true;error=null
            try { events=fetchSportsCatalogue(next.first) }
            catch(e:Exception){events=emptyList();error=e.message?: "Could not load sports events."}
            finally{loading=false}
        }
    }
    fun chooseEvent(event:SportsEvent) {
        selectedEvent=event;streams=emptyList();streamError=null
        scope.launch {
            loadingStreams=true
            try { streams=fetchSportsStreams(event.id);if(streams.isEmpty())streamError="No streams are currently listed for this event." }
            catch(e:Exception){streamError=e.message?: "Could not load event streams."}
            finally{loadingStreams=false}
        }
    }
    LaunchedEffect(Unit){load(sportsCatalogues.first())}
    BackHandler(enabled=selectedEvent!=null){selectedEvent=null}

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=18.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if(catalogue.first=="sports_live")"Live Now - Sport" else catalogue.second,color=Color.White,fontSize=29.sp,fontWeight=FontWeight.Normal,maxLines=1)
                Text("Sports Streams",color=Color(0xFF92929A),fontSize=14.sp)
            }
            Text("↻",color=Color.White,fontSize=25.sp,modifier=Modifier.clickable{load(catalogue)}.padding(8.dp))
        }
        LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
            items(sportsCatalogues,key={it.first}) { item ->
                Column(Modifier.clickable{load(item)}.padding(vertical=8.dp)) {
                    Text(item.second.uppercase(),color=if(catalogue.first==item.first)Color.White else Color(0xFFB0B0B5),fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
                    if(catalogue.first==item.first){Spacer(Modifier.height(5.dp));Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFE53935),RoundedCornerShape(2.dp)))}
                }
            }
        }
        when {
            loading&&events.isEmpty()->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator(color=Color(0xFFE53935))}
            error!=null->Column(Modifier.fillMaxWidth().padding(20.dp).nexvioGlass(RoundedCornerShape(14.dp)).padding(16.dp)){
                Text("Sports catalogue unavailable",color=Color.White,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(6.dp));Text(error.orEmpty(),color=Color(0xFFB0B0B5),fontSize=13.sp)
                Text("Try again",color=Color(0xFFE53935),modifier=Modifier.clickable{load(catalogue)}.padding(top=12.dp))
            }
            events.isEmpty()&&!loading->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("No events are listed in this category right now.",color=Color(0xFF92929A))}
            else->LazyVerticalGrid(
                columns=GridCells.Fixed(3),modifier=Modifier.fillMaxSize(),
                contentPadding=PaddingValues(start=18.dp,end=18.dp,top=10.dp,bottom=100.dp),
                horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)
            ){
                items(events,key={it.id}){event->
                    Column(Modifier.fillMaxWidth().clickable{chooseEvent(event)}){
                        Box {
                            AsyncImage(model=event.poster,contentDescription=event.title,contentScale=ContentScale.Crop,
                                modifier=Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF202027)))
                            Box(Modifier.align(Alignment.TopStart).padding(4.dp).background(Color(0xFFE53935),RoundedCornerShape(3.dp)).padding(horizontal=4.dp,vertical=1.dp)){
                                Text("LIVE",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(event.title,color=Color.White,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=2)
                        Text("LIVE",color=Color(0xFF92929A),fontSize=11.sp,modifier=Modifier.padding(top=3.dp))
                    }
                }
            }
        }
    }
    selectedEvent?.let{event->
        AlertDialog(
            onDismissRequest={if(!loadingStreams)selectedEvent=null},
            title={Text(event.title,color=Color.White)},
            text={Column(Modifier.heightIn(max=360.dp)){
                when{
                    loadingStreams->Row(verticalAlignment=Alignment.CenterVertically){CircularProgressIndicator(Modifier.size(20.dp),color=Color(0xFFE53935),strokeWidth=2.dp);Spacer(Modifier.width(10.dp));Text("Finding available streams…",color=Color.White)}
                    streamError!=null->Text(streamError.orEmpty(),color=Color(0xFFB0B0B5))
                    else->androidx.compose.foundation.lazy.LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        items(streams){stream->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF202027)).clickable{
                                onPlay(TvChannel(
                                    id="sports:"+event.id+":"+stream.url,
                                    name=stream.title.ifBlank{event.title},
                                    streamUrl=stream.url,
                                    logoUrl=event.poster,
                                    category="Sports Streams",
                                    requestHeaders=stream.headers
                                ))
                                selectedEvent=null
                            }.padding(12.dp)){
                                Text(stream.name,color=Color.White,fontWeight=FontWeight.SemiBold)
                                if(stream.title.isNotBlank())Text(stream.title,color=Color(0xFFB0B0B5),fontSize=11.sp)
                            }
                        }
                    }
                }
            }},
            confirmButton={TextButton(onClick={selectedEvent=null}){Text("Close")}},
            containerColor=Color(0xFF17171C),titleContentColor=Color.White,textContentColor=Color.White
        )
    }
}
