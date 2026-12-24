package com.example.fuleme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import android.content.Context
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "fuleme_data")
private val BALANCE = doublePreferencesKey("balance")
private val RECORDS = stringPreferencesKey("records")
private val CUSTOM_NAME = stringPreferencesKey("custom_name")
private val GOALS = stringPreferencesKey("goals")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1687E8), background = Color(0xFFF4F6F9))) { FuLeMeApp(this) } }
    }
}

data class Entry(val kind: String, val category: String, val amount: Double, val time: String, val note: String = "")
data class Goal(val name: String, val target: Double, val saved: Double = 0.0)

private val blue = Color(0xFF1687E8)
private val ink = Color(0xFF182331)
private val muted = Color(0xFF8994A1)
private val bg = Color(0xFFF4F6F9)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuLeMeApp(context: Context) {
    val scope = rememberCoroutineScope()
    val prefs by context.dataStore.data.collectAsState(initial = null)
    var balance by remember { mutableDoubleStateOf(10985.0) }
    var records by remember { mutableStateOf(listOf<Entry>()) }
    var showSheet by remember { mutableStateOf(false) }
    var showCustomize by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showGoalAction by remember { mutableStateOf(false) }
    var showGoalEdit by remember { mutableStateOf(false) }
    var selectedGoalIndex by remember { mutableIntStateOf(-1) }
    var goalAction by remember { mutableStateOf("存入") }
    var goalAmount by remember { mutableStateOf("") }
    var goalName by remember { mutableStateOf("") }
    var goalTarget by remember { mutableStateOf("") }
    var goals by remember { mutableStateOf(listOf<Goal>()) }
    var hideBalance by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("支出") }
    var category by remember { mutableStateOf("餐饮") }
    var amountText by remember { mutableStateOf("0.00") }
    var note by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("现金余额") }
    var customAmount by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("首页") }
    var quickCount by remember { mutableStateOf("1张") }
    val fmt = remember { DecimalFormat("#,##0.00") }
    val totalAssets = balance + goals.sumOf { it.saved }
    val categories = listOf(
        Triple("💼","工资","收入"), Triple("🏅","奖金","收入"), Triple("🕒","兼职","收入"), Triple("🧧","红包","收入"), Triple("•••","其他","both"),
        Triple("🍜","餐饮","支出"), Triple("🛍️","购物","支出"), Triple("🚕","交通","支出"), Triple("🏠","居住","支出"), Triple("🎮","娱乐","支出"),
        Triple("💊","医疗","支出"), Triple("❤️","人情","支出"), Triple("📚","学习","支出"), Triple("📱","通讯","支出"), Triple("•••","其他","both"),
        Triple("🚗","汽车","支出"), Triple("✈️","旅行","支出"), Triple("🎁","礼物","支出"), Triple("🐾","宠物","支出"), Triple("☎️","服务","支出")
    )
    LaunchedEffect(prefs) {
        prefs?.let {
            balance = it[BALANCE] ?: 10985.0
            records = it[RECORDS].orEmpty().split("\n").filter { s -> s.count { c -> c == '|' } >= 3 }.mapNotNull { s ->
                val p=s.split("|"); runCatching { Entry(p[0],p[1],p[2].toDouble(),p[3], p.getOrNull(4).orEmpty().replace("%7C", "|").replace("%0A", "\n")) }.getOrNull()
            }
            customName = it[CUSTOM_NAME] ?: "现金余额"
            goals = it[GOALS].orEmpty().split("\n").filter { line -> line.count { c -> c == '|' } == 2 }.mapNotNull { line ->
                val parts = line.split("|"); runCatching { Goal(parts[0], parts[1].toDouble(), parts[2].toDouble()) }.getOrNull()
            }
        }
    }
    fun persist(b: Double, list: List<Entry>) { scope.launch { context.dataStore.edit {
        it[BALANCE]=b
        it[RECORDS]=list.take(300).joinToString("\n") { e -> "${e.kind}|${e.category}|${e.amount}|${e.time}|${e.note.replace("|", "%7C").replace("\n", "%0A")}" }
        it[CUSTOM_NAME]=customName
        it[GOALS]=goals.joinToString("\n") { g -> "${g.name.replace("|", "")}|${g.target}|${g.saved}" }
    } } }
    fun openEntry(k: String) { kind=k; category=if(k=="收入") "工资" else "餐饮"; amountText="0.00"; note=""; showSheet=true }

    Column(Modifier.fillMaxSize().background(bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal=16.dp, vertical=12.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("☰", fontSize=21.sp, color=ink)
            Spacer(Modifier.width(10.dp))
            Text("富了么", fontSize=19.sp, fontWeight=FontWeight.Bold, color=ink)
            Spacer(Modifier.weight(1f))
            listOf("首页","账单","目标").forEach { t ->
                Column(Modifier.clickable { activeTab=t }.padding(horizontal=9.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(t, fontSize=13.sp, color=if(activeTab==t) ink else muted, fontWeight=if(activeTab==t) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(18.dp).height(2.dp).clip(RoundedCornerShape(4.dp)).background(if(activeTab==t) blue else Color.Transparent))
                }
            }
        }
        if(activeTab=="目标") {
            LazyColumn(Modifier.weight(1f), contentPadding=PaddingValues(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                item { Row(verticalAlignment=Alignment.CenterVertically) { Text("我的目标", fontSize=20.sp, fontWeight=FontWeight.Bold, color=ink); Spacer(Modifier.weight(1f)); Button(onClick={showGoalDialog=true}) { Text("+ 新目标") } } }
                if(goals.isEmpty()) item { Text("还没有目标，给自己设一个小目标吧。", color=muted, modifier=Modifier.padding(vertical=24.dp)) }
                itemsIndexed(goals) { index, g ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(16.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) { Text(g.name, color=ink, fontWeight=FontWeight.SemiBold, fontSize=15.sp); Spacer(Modifier.weight(1f)); Text("${(if(g.target>0) (g.saved/g.target*100).toInt().coerceIn(0,100) else 0)}%", color=blue, fontWeight=FontWeight.Bold) }
                        LinearProgressIndicator(progress={if(g.target>0) (g.saved/g.target).toFloat().coerceIn(0f,1f) else 0f}, modifier=Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)))
                        Text("已存 ¥${fmt.format(g.saved)} / 目标 ¥${fmt.format(g.target)}", color=muted, fontSize=11.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                            Button(onClick={selectedGoalIndex=index; goalAction="存入"; goalAmount=""; showGoalAction=true}, modifier=Modifier.weight(1f)) { Text("存入") }
                            OutlinedButton(onClick={selectedGoalIndex=index; goalAction="取出"; goalAmount=""; showGoalAction=true}, modifier=Modifier.weight(1f), enabled=g.saved>0) { Text("取出") }
                            OutlinedButton(onClick={selectedGoalIndex=index; goalName=g.name; goalTarget=g.target.toString(); showGoalEdit=true}) { Text("编辑") }
                        }
                    }
                }
            }
        } else if(activeTab=="账单") {
            LazyColumn(Modifier.weight(1f), contentPadding=PaddingValues(14.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                item { Text("全部账单", fontSize=20.sp, fontWeight=FontWeight.Bold, color=ink, modifier=Modifier.padding(vertical=8.dp)) }
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(14.dp), horizontalArrangement=Arrangement.SpaceBetween) {
                        Column { Text("收入", color=muted, fontSize=11.sp); Text("¥${fmt.format(monthRecords(records).filter { it.kind=="收入" }.sumOf { it.amount })}", color=Color(0xFF18A878), fontWeight=FontWeight.Bold) }
                        Column { Text("支出", color=muted, fontSize=11.sp); Text("¥${fmt.format(monthRecords(records).filter { it.kind=="支出" }.sumOf { it.amount })}", color=Color(0xFFE66B6B), fontWeight=FontWeight.Bold) }
                        Column { Text("笔数", color=muted, fontSize=11.sp); Text("${monthRecords(records).size}", color=ink, fontWeight=FontWeight.Bold) }
                    }
                }
                if(records.isEmpty()) item { Text("暂无账单记录", color=muted, modifier=Modifier.padding(24.dp)) }
                items(records) { e ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).padding(13.dp), verticalAlignment=Alignment.CenterVertically) {
                        Text(if(e.kind=="收入") "＋" else "−", color=if(e.kind=="收入") Color(0xFF18A878) else Color(0xFFE66B6B), fontSize=20.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { Text(e.category, color=ink, fontSize=13.sp); Text(if(e.note.isBlank()) e.time else "${e.time} · ${e.note}", color=muted, fontSize=10.sp) }
                        Text("${if(e.kind=="收入") "+" else "-"}¥${fmt.format(e.amount)}", color=ink, fontSize=13.sp, fontWeight=FontWeight.SemiBold)
                    }
                }
            }
        } else {
        LazyColumn(Modifier.weight(1f), contentPadding=PaddingValues(bottom=14.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal=17.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("日常账本  ⌄", color=Color(0xFF596575), fontSize=12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("◉  ◁  ↶", color=muted, fontSize=14.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("总资产", color=muted, fontSize=11.sp)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(if(hideBalance) "¥ ******" else "¥ ${fmt.format(totalAssets)}", fontSize=31.sp, fontWeight=FontWeight.Bold, color=ink)
                        Spacer(Modifier.width(8.dp)); Text(if(hideBalance) "显示" else "隐藏", color=muted, fontSize=10.sp, modifier=Modifier.clickable { hideBalance = !hideBalance })
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                        MiniStat("本月收入", if(hideBalance) "******" else fmt.format(monthRecords(records).filter { it.kind=="收入" }.sumOf { it.amount }))
                        MiniStat("本月支出", if(hideBalance) "******" else fmt.format(monthRecords(records).filter { it.kind=="支出" }.sumOf { it.amount }))
                        MiniStat("本月结余", if(hideBalance) "******" else fmt.format(monthRecords(records).filter { it.kind=="收入" }.sumOf { it.amount }-monthRecords(records).filter { it.kind=="支出" }.sumOf { it.amount }))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF4F8FC)).clickable { openEntry("收入") }.padding(9.dp)) {
                            Text("💸 $customName", color=Color(0xFF657386), fontSize=11.sp); Text(if(hideBalance) "¥ ******" else "¥${fmt.format(balance)}", color=ink, fontWeight=FontWeight.SemiBold, fontSize=14.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("存入", color=blue, fontSize=12.sp, modifier=Modifier.clickable { openEntry("收入") }.padding(8.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("+ 新目标", color=blue, fontSize=12.sp, modifier=Modifier.clickable { showGoalDialog=true }.padding(8.dp))
                    }
                    Spacer(Modifier.height(9.dp))
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal=15.dp)) {
                    BanknoteStack(balance)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                        Text(customName, color=muted, fontSize=11.sp)
                        Text(if(hideBalance) "¥ ******" else "¥ ${fmt.format(balance)}", color=ink, fontSize=12.sp, fontWeight=FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(9.dp))
                    Divider(color=Color(0xFFF0F2F5))
                    Row(Modifier.fillMaxWidth().padding(vertical=10.dp), horizontalArrangement=Arrangement.SpaceBetween) {
                        Text("▣  二维码收款", color=blue, fontSize=11.sp)
                        Text("账单明细  ›", color=blue, fontSize=11.sp, modifier=Modifier.clickable { activeTab="账单" })
                        Text("资金管理  ›", color=blue, fontSize=11.sp, modifier=Modifier.clickable { showCustomize=true })
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top=8.dp).background(Color.White).padding(horizontal=14.dp, vertical=10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("快捷金额", fontWeight=FontWeight.Bold, fontSize=13.sp, color=ink)
                        Spacer(Modifier.weight(1f))
                        Text("自定义  ›", color=blue, fontSize=11.sp, modifier=Modifier.clickable { showCustomize=true })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        listOf("¥100","¥200","¥500","¥1,000","¥5,000").forEach { v ->
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(Color(0xFFF1F6FC)).clickable {
                                amountText=v.replace("¥","").replace(",",""); openEntry("收入"); amountText=v.replace("¥","").replace(",","")
                            }.padding(vertical=9.dp), contentAlignment=Alignment.Center) {
                                Text(v, color=Color(0xFF397AB8), fontSize=10.sp, fontWeight=FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Button(onClick={openEntry("收入")}, modifier=Modifier.weight(1f).height(38.dp), contentPadding=PaddingValues(0.dp), shape=RoundedCornerShape(8.dp)) { Text("+ 存入", fontSize=12.sp) }
                        OutlinedButton(onClick={openEntry("支出")}, modifier=Modifier.weight(1f).height(38.dp), contentPadding=PaddingValues(0.dp), shape=RoundedCornerShape(8.dp)) { Text("− 取出", fontSize=12.sp) }
                        OutlinedButton(onClick={showCustomize=true}, modifier=Modifier.weight(1f).height(38.dp), contentPadding=PaddingValues(0.dp), shape=RoundedCornerShape(8.dp)) { Text("资金设置", fontSize=12.sp) }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=11.dp), horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(if(activeTab=="账单") "全部账单" else "最近记录", fontWeight=FontWeight.Bold, fontSize=14.sp, color=ink)
                    Text("全部  ›", color=blue, fontSize=11.sp)
                }
            }
            if(records.isEmpty()) item { Text("暂无记录", color=muted, fontSize=12.sp, modifier=Modifier.fillMaxWidth().padding(25.dp), textAlign=androidx.compose.ui.text.style.TextAlign.Center) }
            items(records) { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp, vertical=3.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(12.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text(if(e.kind=="收入") "＋" else "−", color=if(e.kind=="收入") Color(0xFF18A878) else Color(0xFFE66B6B), fontSize=20.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { Text(e.category, color=ink, fontSize=13.sp); Text(if(e.note.isBlank()) e.time else "${e.time} · ${e.note}", color=muted, fontSize=10.sp, maxLines=1) }
                    Text("${if(e.kind=="收入") "+" else "-"}¥${fmt.format(e.amount)}", color=ink, fontSize=13.sp, fontWeight=FontWeight.SemiBold)
                }
            }
        }
        }
        Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(vertical=8.dp), horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf("首页","账单","目标","我的").forEach { t -> Column(Modifier.clickable { activeTab=t }.padding(horizontal=12.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                Text(when(t){"首页"->"⌂";"账单"->"▤";"目标"->"◎";else->"☻"}, color=if(activeTab==t) blue else muted, fontSize=18.sp)
                Text(t, color=if(activeTab==t) blue else muted, fontSize=10.sp)
            } }
        }
    }

    if(showSheet) {
        ModalBottomSheet(onDismissRequest={showSheet=false}, containerColor=Color.White, dragHandle={BottomSheetDefaults.DragHandle()}) {
            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("支出", color=if(kind=="支出") ink else muted, fontWeight=FontWeight.Bold, fontSize=17.sp, modifier=Modifier.clickable { kind="支出" })
                    Spacer(Modifier.width(18.dp))
                    Text("收入", color=if(kind=="收入") ink else muted, fontWeight=FontWeight.Bold, fontSize=17.sp, modifier=Modifier.clickable { kind="收入" })
                    Spacer(Modifier.weight(1f))
                    Text("×", color=muted, fontSize=23.sp, modifier=Modifier.clickable { showSheet=false })
                }
                val visibleCats=categories.filter { it.third=="both" || it.third==kind }
                visibleCats.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                        row.forEach { item ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if(category==item.second) Color(0xFFEAF4FF) else Color.White).clickable { category=item.second }.padding(vertical=7.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(item.first, fontSize=19.sp); Text(item.second, fontSize=10.sp, color=if(category==item.second) blue else Color(0xFF596575))
                            }
                        }
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("今天 ${SimpleDateFormat("HH:mm",Locale.CHINA).format(Date())}", color=muted, fontSize=10.sp)
                    Spacer(Modifier.weight(1f)); Text("分类管理", color=blue, fontSize=10.sp, modifier=Modifier.clickable { showCustomize=true })
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("¥", color=ink, fontSize=25.sp, fontWeight=FontWeight.Bold)
                    Text(amountText, color=ink, fontSize=29.sp, fontWeight=FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text("⌫", color=muted, fontSize=20.sp, modifier=Modifier.clickable { amountText=amountText.dropLast(1).ifBlank { "0" } })
                }
                OutlinedTextField(value=note, onValueChange={note=it}, modifier=Modifier.fillMaxWidth(), placeholder={Text("添加备注（选填）", fontSize=12.sp)}, singleLine=true)
                val keys=listOf("1","2","3","4","5","6","7","8","9",".","0","⌫")
                keys.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            OutlinedButton(onClick={
                                amountText=when(key){"⌫"->amountText.dropLast(1).ifBlank{"0"};"."->if(!amountText.contains(".")) amountText+"." else amountText;else->if(amountText=="0") key else (amountText+key).take(12)}
                            }, modifier=Modifier.weight(1f).height(39.dp), contentPadding=PaddingValues(0.dp), shape=RoundedCornerShape(7.dp)) { Text(key, fontSize=15.sp) }
                        }
                    }
                }
                Button(onClick={
                    val amount=amountText.toDoubleOrNull()
                    if(amount!=null && amount>0) {
                        val next=if(kind=="收入") balance+amount else balance-amount
                        if(kind=="支出" && amount>balance) return@Button
                        val e=Entry(kind,category,amount,SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(Date()),note)
                        balance=next; records=listOf(e)+records; persist(next,records); amountText="0.00"; note=""; showSheet=false
                    }
                }, modifier=Modifier.fillMaxWidth().height(46.dp), shape=RoundedCornerShape(9.dp)) { Text(if(kind=="收入") "记收入" else "记支出") }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if(showGoalAction && selectedGoalIndex in goals.indices) {
        val g = goals[selectedGoalIndex]
        AlertDialog(onDismissRequest={showGoalAction=false}, title={Text("${goalAction}到「${g.name}」")}, text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("当前可用余额：¥${fmt.format(balance)}", color=muted, fontSize=12.sp)
                Text("目标已存：¥${fmt.format(g.saved)}", color=muted, fontSize=12.sp)
                OutlinedTextField(value=goalAmount,onValueChange={goalAmount=it.filter { c -> c.isDigit() || c=='.' }},label={Text("金额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                Text(if(goalAction=="存入") "存入后可用余额减少，目标储蓄增加；总资产不变。" else "取出后可用余额增加，目标储蓄减少。", color=muted, fontSize=11.sp)
            }
        }, confirmButton={TextButton(onClick={
            val amount=goalAmount.toDoubleOrNull()
            if(amount!=null && amount>0) {
                val current=goals[selectedGoalIndex]
                if(goalAction=="存入" && amount<=balance) {
                    balance-=amount; goals=goals.toMutableList().also { it[selectedGoalIndex]=current.copy(saved=current.saved+amount) }
                    records=listOf(Entry("目标存入",current.name,amount,SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(Date())))+records
                    persist(balance,records)
                    showGoalAction=false
                } else if(goalAction=="取出" && amount<=current.saved) {
                    balance+=amount; goals=goals.toMutableList().also { it[selectedGoalIndex]=current.copy(saved=(current.saved-amount).coerceAtLeast(0.0)) }
                    records=listOf(Entry("目标取出",current.name,amount,SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(Date())))+records
                    persist(balance,records)
                    showGoalAction=false
                }
            }
        }) { Text("确认") }}, dismissButton={TextButton(onClick={showGoalAction=false}){Text("取消")}})
    }
    if(showGoalEdit && selectedGoalIndex in goals.indices) {
        AlertDialog(onDismissRequest={showGoalEdit=false}, title={Text("编辑储蓄目标")}, text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value=goalName,onValueChange={goalName=it},label={Text("目标名称")},singleLine=true)
                OutlinedTextField(value=goalTarget,onValueChange={goalTarget=it.filter { c -> c.isDigit() || c=='.' }},label={Text("目标金额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                Text("已存金额会保留；新目标金额不能低于已存金额。", color=muted, fontSize=11.sp)
            }
        }, confirmButton={TextButton(onClick={
            val target=goalTarget.toDoubleOrNull(); val old=goals[selectedGoalIndex]
            if(goalName.isNotBlank() && target!=null && target>=old.saved) {
                goals=goals.toMutableList().also { it[selectedGoalIndex]=old.copy(name=goalName.trim(),target=target) }
                persist(balance,records); showGoalEdit=false
            }
        }) { Text("保存") }}, dismissButton={
            Row { TextButton(onClick={
                val old=goals[selectedGoalIndex]
                balance+=old.saved
                goals=goals.toMutableList().also { it.removeAt(selectedGoalIndex) }
                persist(balance,records); showGoalEdit=false
            }) { Text("删除并退回余额", color=Color(0xFFE05B5B)) }; TextButton(onClick={showGoalEdit=false}) { Text("取消") } }
        })
    }

    if(showGoalDialog) {
        AlertDialog(onDismissRequest={showGoalDialog=false}, title={Text("创建储蓄目标")}, text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value=goalName,onValueChange={goalName=it},label={Text("目标名称")},singleLine=true)
                OutlinedTextField(value=goalTarget,onValueChange={goalTarget=it.filter { c -> c.isDigit() || c=='.' }},label={Text("目标金额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                Text("例如：旅行基金、买手机、应急储备。", color=muted, fontSize=11.sp)
            }
        }, confirmButton={ TextButton(onClick={
            val target=goalTarget.toDoubleOrNull()
            if(goalName.isNotBlank() && target!=null && target>0) { goals=goals+Goal(goalName.trim(),target); persist(balance,records); goalName=""; goalTarget=""; showGoalDialog=false; activeTab="目标" }
        }) { Text("创建") } }, dismissButton={TextButton(onClick={showGoalDialog=false}){Text("取消")}})
    }
    if(showCustomize) {
        AlertDialog(onDismissRequest={showCustomize=false}, title={Text("自定义资金")}, text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value=customName,onValueChange={customName=it},label={Text("资金名称")},singleLine=true)
                OutlinedTextField(value=customAmount,onValueChange={customAmount=it.filter { c->c.isDigit()||c=='.' }},label={Text("设置总余额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                Text("可自定义资金名称和首页显示余额。", color=muted, fontSize=11.sp)
            }
        }, confirmButton={ TextButton(onClick={
            customName=customName.trim().ifBlank { "现金余额" }; customAmount.toDoubleOrNull()?.let { if(it>=0) balance=it }; persist(balance,records); showCustomize=false
        }) { Text("保存") } }, dismissButton={TextButton(onClick={showCustomize=false}){Text("取消")}})
    }
}

private fun monthRecords(records: List<Entry>): List<Entry> {
    val month = SimpleDateFormat("yyyy-MM", Locale.CHINA).format(Date())
    val legacyMonth = SimpleDateFormat("MM", Locale.CHINA).format(Date())
    return records.filter { entry ->
        if (entry.time.length >= 7 && entry.time[4] == '-') entry.time.startsWith(month)
        else entry.time.take(2) == legacyMonth
    }
}

@Composable
fun MiniStat(label:String,value:String) {
    Column { Text(label,color=muted,fontSize=10.sp); Text("¥$value",color=ink,fontSize=12.sp,fontWeight=FontWeight.SemiBold) }
}

@Composable
fun BanknoteStack(balance:Double) {
    Canvas(Modifier.fillMaxWidth().height(190.dp).padding(horizontal=4.dp, vertical=2.dp)) {
        val w = size.width
        val h = size.height
        val density = this
        val noteW = w * 0.82f
        val noteH = 72.dp.toPx()
        val baseX = w * 0.09f
        val baseY = h * 0.17f

        // Decorative RMB-inspired banknotes: recognizable denomination, bank title,
        // ornamental border, security strip and a stylized central portrait medallion.
        // These are original illustrations, not scans or reproductions of legal tender.
        // Current standard RMB banknote denominations: 1, 5, 10, 20, 50 and 100 yuan.
        // The colors are illustrative and do not reproduce legal-tender security artwork.
        val notePalette = listOf(
            Triple(Color(0xFFE4E8D2), Color(0xFF87965A), "1"),
            Triple(Color(0xFFE8DCEC), Color(0xFF9A76A8), "5"),
            Triple(Color(0xFFDCE8F2), Color(0xFF668EBA), "10"),
            Triple(Color(0xFFE8D9C8), Color(0xFFB88C69), "20"),
            Triple(Color(0xFFDDE9D8), Color(0xFF789B7D), "50"),
            Triple(Color(0xFFF4D4D2), Color(0xFFC86F70), "100")
        )

        fun drawLabel(text: String, x: Float, y: Float, sizePx: Float, color: Color, bold: Boolean = false) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sizePx
                this.color = color.toArgb()
                typeface = if (bold) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                           else android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            }
            drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
        }

        for (i in 5 downTo 0) {
            val (paper, accent, denomination) = notePalette[i]
            val dx = i * 3.2.dp.toPx()
            val dy = i * 7.0.dp.toPx()
            val left = baseX + dx
            val top = baseY + dy
            val right = left + noteW - i * 2.dp.toPx()
            val bottom = top + noteH
            val radius = 7.dp.toPx()

            // Soft drop shadow and paper body
            drawRoundRect(Color(0x26000000), Offset(left + 2.dp.toPx(), top + 3.dp.toPx()),
                Size(right - left, bottom - top), CornerRadius(radius))
            drawRoundRect(
                brush = Brush.linearGradient(listOf(paper, paper.copy(red = (paper.red * 0.94f).coerceAtLeast(0f)), Color(0xFFFFF7F0))),
                topLeft = Offset(left, top), size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(radius)
            )
            drawRoundRect(accent.copy(alpha = 0.82f), Offset(left + 4.dp.toPx(), top + 4.dp.toPx()),
                Size(right - left - 8.dp.toPx(), bottom - top - 8.dp.toPx()),
                CornerRadius(5.dp.toPx()), style = Stroke(1.dp.toPx()))

            // Fine guilloche-style parallel curves and corner ornaments
            for (line in 0..4) {
                val yy = top + 12.dp.toPx() + line * 3.2.dp.toPx()
                drawLine(accent.copy(alpha = 0.23f), Offset(left + 9.dp.toPx(), yy),
                    Offset(right - 9.dp.toPx(), yy + 1.5.dp.toPx()), 0.65.dp.toPx())
            }
            for (cornerX in listOf(left + 9.dp.toPx(), right - 9.dp.toPx())) {
                drawCircle(accent.copy(alpha = 0.55f), 4.dp.toPx(), Offset(cornerX, top + 10.dp.toPx()), style = Stroke(0.8.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.35f), 2.dp.toPx(), Offset(cornerX, bottom - 10.dp.toPx()), style = Stroke(0.7.dp.toPx()))
            }

            // Security strip
            drawRoundRect(accent.copy(alpha = 0.24f), Offset(left + 13.dp.toPx(), top + 8.dp.toPx()),
                Size(5.dp.toPx(), noteH - 16.dp.toPx()), CornerRadius(2.dp.toPx()))
            for (dash in 0..5) {
                val yy = top + 13.dp.toPx() + dash * 8.dp.toPx()
                drawLine(accent.copy(alpha = 0.6f), Offset(left + 14.dp.toPx(), yy),
                    Offset(left + 17.dp.toPx(), yy + 3.dp.toPx()), 0.8.dp.toPx())
            }

            // Portrait medallion (stylized silhouette, not a real person's likeness)
            val cx = left + (right - left) * 0.56f
            val cy = top + noteH * 0.56f
            drawCircle(Color(0xFFFFF5E9).copy(alpha = 0.58f), 22.dp.toPx(), Offset(cx, cy))
            drawCircle(accent.copy(alpha = 0.72f), 19.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(accent.copy(alpha = 0.42f), 15.dp.toPx(), Offset(cx, cy), style = Stroke(0.7.dp.toPx()))
            // Head and shoulders form a simple engraved cameo
            drawOval(accent.copy(alpha = 0.55f), Offset(cx - 5.dp.toPx(), cy - 12.dp.toPx()),
                Size(10.dp.toPx(), 12.dp.toPx()))
            val shoulders = Path().apply {
                moveTo(cx - 13.dp.toPx(), cy + 13.dp.toPx())
                cubicTo(cx - 12.dp.toPx(), cy + 1.dp.toPx(), cx + 12.dp.toPx(), cy + 1.dp.toPx(), cx + 13.dp.toPx(), cy + 13.dp.toPx())
                close()
            }
            drawPath(shoulders, accent.copy(alpha = 0.48f))

            // Denomination numerals and bank title
            drawLabel(denomination, left + 22.dp.toPx(), top + 27.dp.toPx(), 15.dp.toPx(), accent, true)
            drawLabel("中国人民银行", left + 22.dp.toPx(), top + 43.dp.toPx(), 6.3.dp.toPx(), accent, true)
            drawLabel("YUAN  RENMINBI", left + 22.dp.toPx(), top + 54.dp.toPx(), 5.dp.toPx(), accent)
            drawLabel(denomination, right - 27.dp.toPx(), bottom - 10.dp.toPx(), 10.dp.toPx(), accent, true)

            // Small serial-like ornamental marks
            drawLabel("A  026  888888", left + 22.dp.toPx(), bottom - 9.dp.toPx(), 4.5.dp.toPx(), accent.copy(alpha = 0.85f))
        }

        // Front green notes make the pile visibly layered, like a stack of mixed bills.
        for (i in 0..2) {
            val left = w * 0.15f + i * 7.dp.toPx()
            val top = h * 0.72f + i * 3.dp.toPx()
            val noteWidth = w * 0.70f
            val noteHeight = 28.dp.toPx()
            drawRoundRect(Color(0x28000000), Offset(left + 2.dp.toPx(), top + 2.dp.toPx()),
                Size(noteWidth, noteHeight), CornerRadius(4.dp.toPx()))
            drawRoundRect(Color(0xFFDCE9D7), Offset(left, top), Size(noteWidth, noteHeight), CornerRadius(4.dp.toPx()))
            drawRoundRect(Color(0xFF83A486), Offset(left + 4.dp.toPx(), top + 3.dp.toPx()),
                Size(noteWidth - 8.dp.toPx(), noteHeight - 6.dp.toPx()), CornerRadius(3.dp.toPx()), style = Stroke(0.8.dp.toPx()))
            drawCircle(Color(0xFFB4CDB0), 8.dp.toPx(), Offset(left + noteWidth * 0.52f, top + noteHeight * 0.5f))
            drawCircle(Color(0xFF739775), 5.dp.toPx(), Offset(left + noteWidth * 0.52f, top + noteHeight * 0.5f), style = Stroke(0.7.dp.toPx()))
            drawLabel("20", left + 10.dp.toPx(), top + 18.dp.toPx(), 9.dp.toPx(), Color(0xFF668B6A), true)
        }

        // Small decorative coin set: 1 yuan, 5 jiao and 1 jiao.
        val coinSpecs = listOf(
            Triple(18.dp.toPx(), Color(0xFFD8D0B2), "1元"),
            Triple(15.dp.toPx(), Color(0xFFC9C9C9), "5角"),
            Triple(12.dp.toPx(), Color(0xFFD9C7A0), "1角")
        )
        coinSpecs.forEachIndexed { index, spec ->
            val (radius, metal, label) = spec
            val cx = w * 0.80f + index * 19.dp.toPx()
            val cy = h * 0.77f - index * 4.dp.toPx()
            drawCircle(Color(0x30000000), radius, Offset(cx + 1.5.dp.toPx(), cy + 2.dp.toPx()))
            drawCircle(metal, radius, Offset(cx, cy))
            drawCircle(Color(0xFF9C9278).copy(alpha = 0.8f), radius - 2.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(Color(0xFFFFF8E7).copy(alpha = 0.65f), radius - 5.dp.toPx(), Offset(cx, cy), style = Stroke(0.7.dp.toPx()))
            drawLabel(label, cx - radius * 0.55f, cy + 2.dp.toPx(), (radius * 0.65f).coerceAtLeast(5.dp.toPx()), Color(0xFF756B55), true)
        }
    }
}

