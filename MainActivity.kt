package ir.yaftabad.shohada

import android.app.*
import android.content.*
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.*
import kotlinx.coroutines.launch
import java.util.Calendar
import android.icu.util.PersianCalendar
import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale

@Entity(tableName = "personal_events")
data class PersonalEvent(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String, val description: String = "", val jalaliDate: String,
    val reminderHour: Int = 9, val reminderMinute: Int = 0, val remind: Boolean = true)

@Dao
interface EventDao {
    @Query("SELECT * FROM personal_events ORDER BY jalaliDate") suspend fun all(): List<PersonalEvent>
    @Insert suspend fun add(event: PersonalEvent): Long
    @Update suspend fun update(event: PersonalEvent)
    @Delete suspend fun delete(event: PersonalEvent)
}
@Database(entities = [PersonalEvent::class], version = 1, exportSchema = false)
abstract class AppDb: RoomDatabase() {
    abstract fun events(): EventDao
    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "shohada_calendar.db").build().also { instance = it }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("memorials", "یادآوری مناسبت‌ها", NotificationManager.IMPORTANCE_HIGH)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        setContent { CalendarApp(AppDb.get(this), this) }
    }
}
@Composable
fun CalendarApp(db: AppDb, context: Context) {
    val scope = rememberCoroutineScope()
    var events by remember { mutableStateOf(listOf<PersonalEvent>()) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(0) }
    var yearOffset by remember { mutableIntStateOf(0) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var dark by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { events = db.events().all() }
    val pc = PersianCalendar()
    pc.add(PersianCalendar.YEAR, yearOffset); pc.add(PersianCalendar.MONTH, monthOffset)
    val monthName = listOf("فروردین","اردیبهشت","خرداد","تیر","مرداد","شهریور","مهر","آبان","آذر","دی","بهمن","اسفند")[pc.get(PersianCalendar.MONTH)]
    val year = pc.get(PersianCalendar.YEAR)
    MaterialTheme(colorScheme = if(dark) darkColorScheme() else lightColorScheme()) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Scaffold(bottomBar = { NavigationBar {
                NavigationBarItem(selected=tab==0,onClick={tab=0},icon={},label={Text("تقویم")})
                NavigationBarItem(selected=tab==1,onClick={tab=1},icon={},label={Text("مناسبت‌ها")})
                NavigationBarItem(selected=tab==2,onClick={tab=2},icon={},label={Text("تنظیمات")})
            } }) { pad ->
                LazyColumn(Modifier.fillMaxSize().padding(pad).padding(16.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                    item {
                        Text("تقویم شهدای یافت‌آباد", style=MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text("یادمان دلاورمردان، ماندگار در تاریخ")
                        Spacer(Modifier.height(16.dp))
                    }
                    if(tab==0) {
                        item { Row(verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={monthOffset--}) { Text("ماه قبل") }
                            Text("$monthName $year", style=MaterialTheme.typography.titleLarge)
                            TextButton(onClick={monthOffset++}) { Text("ماه بعد") }
                        } }
                        item { Text("تقویم شمسی با محاسبات تقویم فارسی اندروید", color=MaterialTheme.colorScheme.secondary) }
                        item { Row { TextButton(onClick={yearOffset--}){Text("سال قبل")}; TextButton(onClick={yearOffset=0;monthOffset=0}){Text("امروز")}; TextButton(onClick={yearOffset++}){Text("سال بعد")} } }
                        item { Text("مناسبت‌های ثبت‌شده", style=MaterialTheme.typography.titleMedium) }
                        items(events) { e -> EventRow(e) { scope.launch { db.events().delete(e); events=db.events().all() } } }
                    } else if(tab==1) {
                        item { Text("ثبت رویداد شخصی", style=MaterialTheme.typography.titleLarge) }
                        item { OutlinedTextField(title,{title=it},label={Text("عنوان رویداد")},modifier=Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(desc,{desc=it},label={Text("توضیحات")},modifier=Modifier.fillMaxWidth()) }
                        item { Button(onClick={
                            if(title.isNotBlank()) scope.launch {
                                val p=PersianCalendar()
                                val date="${p.get(PersianCalendar.YEAR)}/${p.get(PersianCalendar.MONTH)+1}/${p.get(PersianCalendar.DATE)}"
                                val ev=PersonalEvent(title=title,description=desc,jalaliDate=date)
                                db.events().add(ev); events=db.events().all(); title=""; desc=""
                                schedule(context, ev)
                            }
                        }, modifier=Modifier.fillMaxWidth()) { Text("ذخیره رویداد و یادآوری") } }
                        items(events) { e -> EventRow(e) { scope.launch { db.events().delete(e); events=db.events().all() } } }
                        item { Text("رویدادهای شخصی روی همین دستگاه ذخیره می‌شوند.") }
                    } else {
                        item { Text("تنظیمات", style=MaterialTheme.typography.titleLarge) }
                        item { Row(verticalAlignment=Alignment.CenterVertically) { Text("حالت تیره"); Switch(dark,{dark=it}) } }
                        item { Text("یادآوری‌ها با اعلان واقعی اندروید تنظیم می‌شوند؛ اجازه اعلان و هشدار دقیق ممکن است در تنظیمات سیستم لازم باشد.") }
                        item { Button(onClick={ val i=Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://t.me/Shohadaye_YaftAbad")); context.startActivity(i) }) { Text("ارتباط با ما در تلگرام") } }
                        item { Text("درباره برنامه: تقویم شهدای یافت‌آباد") }
                        item { Text("نسخه اولیه پروژه؛ اتصال امن مدیران و همگام‌سازی ابری پس از پیکربندی Firebase تکمیل می‌شود.", color=MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}
@Composable fun EventRow(e: PersonalEvent, delete: ()->Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical=5.dp)) {
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(e.title, style=MaterialTheme.typography.titleMedium); Text(e.jalaliDate); if(e.description.isNotBlank()) Text(e.description) }
            TextButton(onClick=delete) { Text("حذف") }
        }
    }
}
fun schedule(context: Context, e: PersonalEvent) {
    val intent=Intent(context, ReminderReceiver::class.java).putExtra("title",e.title).putExtra("id",e.id.toInt())
    val pi=PendingIntent.getBroadcast(context,e.id.toInt(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val alarm=context.getSystemService(AlarmManager::class.java)
    val at=Calendar.getInstance().apply { add(Calendar.MINUTE,1); set(Calendar.SECOND,0) }.timeInMillis
    if(Build.VERSION.SDK_INT>=31 && !alarm.canScheduleExactAlarms()) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
    else alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi)
}
class ReminderReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title=intent.getStringExtra("title") ?: "یادآوری مناسبت"
        val n=Notification.Builder(context,"memorials").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("تقویم شهدای یافت‌آباد").setContentText(title).setAutoCancel(true).build()
        if(Build.VERSION.SDK_INT<33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)
            context.getSystemService(NotificationManager::class.java).notify(intent.getIntExtra("id",1),n)
    }
}
