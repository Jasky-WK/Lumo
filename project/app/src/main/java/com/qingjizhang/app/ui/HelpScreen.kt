package com.qingjizhang.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.BuildConfig
import com.qingjizhang.app.data.Changelog
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.exportDiagnostics
import com.qingjizhang.app.vm.toast
import java.io.File
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 帮助与反馈（O1）：常见问题 + 更新日志 + 本地数据说明（N29）。
 * 全部为本地静态内容，不需要联网。
 */
@Composable
fun HelpScreen(vm: AppViewModel, onBack: () -> Unit) {
    var showLog by remember { mutableStateOf(false) }
    var showReminderHelp by remember { mutableStateOf(false) }
    // v2.14.1：意见反馈入口——把「想反馈但找不到地方」的门槛降到一次点击
    var showFeedback by remember { mutableStateOf(false) }
    val expandFaq = remember { mutableStateMapOf<Int, Boolean>() }
    val context = LocalContext.current

    // 备份 / 日志目录都写在本机（优先「下载」，App 私有目录兜底），这里只读地展示概况
    var dirRev by remember { mutableIntStateOf(0) }
    val extDir = context.getExternalFilesDir(null)
    val backupDirs = buildList {
        if (extDir != null) add(File(extDir, "backups"))
        add(File(context.filesDir, "backups"))
    }
    val logDirs = buildList {
        if (extDir != null) add(File(extDir, "Lumo日志"))
        add(File(context.filesDir, "Lumo日志"))
    }
    val backupStat = remember(dirRev) { scanDirs(backupDirs) }
    val logStat = remember(dirRev) { scanDirs(logDirs) }

    // v2.65.0：顶栏钉住 + 模糊
    GlassPageScaffold(title = "帮助与反馈", onBack = onBack) { chromeTop ->
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 14.dp).padding(top = chromeTop)) {

            // 版本卡
            CardBox {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Book, Primary, size = 42.dp, iconSize = 21.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Lumo", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "版本 v" + BuildConfig.VERSION_NAME + " · Light up your wealth",
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        SmallButton("更新日志", Icons.Rounded.History) { showLog = !showLog }
                        SmallButton("反馈建议", Icons.Rounded.ChatBubbleOutline) {
                            vm.toast("Bug 反馈请到酷安找「悲伤的乔治」；数据都在本机，反馈前建议先备份")
                        }
                    }
                }
            }

            // v2.9.1v1：遇到问题时的两个自助入口（提醒不响 / 要反馈 bug）
            if (showReminderHelp) {
                ReminderHelpDialog(
                    context = context,
                    onDismiss = { showReminderHelp = false }
                )
            }

            // v2.14.1：意见反馈——复制一份带版本号/机型的模板，用户贴到哪儿都行
            if (showFeedback) {
                val versionText = "v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")"
                val envText = versionText + " · Android " + Build.VERSION.RELEASE +
                    " · " + Build.BRAND + " " + Build.MODEL
                AppDialog(
                    onDismissRequest = { showFeedback = false },
                    title = { Text("意见反馈", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            Text(
                                "Bug、建议、想加的功能都可以说。",
                                fontSize = TypeScale.body,
                                color = Ink,
                                lineHeight = 20.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "「复制反馈模板」会自动带上版本号和机型，贴到帖子或私信都行。" +
                                    "如果是闪退或数据不对，建议先导出诊断日志一起发——" +
                                    "里面只有版本、机型和崩溃记录，不含金额、备注与账户名。",
                                fontSize = TypeScale.sub,
                                color = Sub,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "当前环境：" + envText,
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val template = "【Lumo 反馈】\n" +
                                "版本：" + envText + "\n\n" +
                                "问题描述：\n（做了什么 → 看到什么 → 期望什么）\n"
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Lumo 反馈", template))
                            }.onSuccess { vm.toast("已复制，粘贴到帖子即可") }
                                .onFailure { vm.toast("复制失败，可以手动写一下版本号") }
                            showFeedback = false
                        }) { Text("复制反馈模板", color = Primary, fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = {
                                vm.exportDiagnostics()
                                showFeedback = false
                            }) { Text("导出日志", color = Sub) }
                            TextButton(onClick = { showFeedback = false }) { Text("关闭", color = Sub) }
                        }
                    }
                )
            }
            SectionTitle("遇到问题？", trailing = "先看这两项")
            CardBox {
                Column {
                    SettingRow(
                        label = "收不到提醒？",
                        value = "系统可能把本地闹钟清掉了",
                        icon = Icons.Rounded.Notifications,
                        iconTint = Orange,
                        onClick = { showReminderHelp = true }
                    )
                    RowDivider()
                    SettingRow(
                        label = "导出诊断日志",
                        value = "存到 下载/Lumo日志，反馈时附上",
                        icon = Icons.Rounded.Save,
                        iconTint = Teal,
                        onClick = { vm.exportDiagnostics() }
                    )
                    RowDivider()
                    SettingRow(
                        label = "意见反馈",
                        value = "Bug、建议、吐槽都可以，一键复制模板",
                        icon = Icons.Rounded.ChatBubbleOutline,
                        iconTint = Primary,
                        onClick = { showFeedback = true }
                    )
                }
            }

            // 作者与反馈（N32）：一直免费 + 反馈渠道，放在最显眼的位置
            SectionTitle("作者与反馈", trailing = "一直免费 · 不靠它收费")
            CardBox {
                Column {
                    InfoRow(
                        Icons.Rounded.FavoriteBorder,
                        Expense,
                        "作者另有工作维持生活，这个 App 一直免费",
                        "不收费、无内购、不接广告，也不靠这个软件赚钱；作者靠其他工作维持生活，" +
                            "写它只是因为自己记账要用。觉得好用，帮忙说一声就足够了。"
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Rounded.ChatBubbleOutline,
                        Primary,
                        "Bug 反馈：酷安 ID「悲伤的乔治」",
                        "发现闪退、数据不对、文案有错或想加功能，到酷安搜索 / 私信「悲伤的乔治」即可；" +
                            "反馈时请顺手写上版本号与复现步骤，定位会快很多。"
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Rounded.CloudOff,
                        Teal,
                        "Light up your wealth",
                        "App 不申请 INTERNET，账单只存在这台手机，反馈也只能由你手动发出去" +
                            "（细节见下方「关于与隐私」）。"
                    )
                }
            }

            // 更新日志：每个版本占一行，点开才展开条目（原来 40 个版本一次性铺满整屏）
            val expandedVersions = remember { mutableStateMapOf<String, Boolean>() }
            if (showLog) {
                // M12：原「账本管理」页的修复提示不单独列出，已并入下面 v1.6.0 的条目里
                SectionTitle("更新日志", trailing = "共 ${Changelog.entries.size} 个版本")
                CardBox {
                    Column {
                        Changelog.entries.forEachIndexed { i, e ->
                            if (i > 0) RowDivider()
                            val expanded = expandedVersions[e.version] == true
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedVersions[e.version] = !expanded }
                                    .padding(horizontal = 15.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "v" + e.version,
                                        fontSize = TypeScale.body,
                                        fontWeight = FontWeight.Bold,
                                        color = Ink
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        e.status,
                                        fontSize = TypeScale.caption,
                                        color = if (e.status.startsWith("已打包")) Income else Sub,
                                        modifier = Modifier
                                            .clip(ContShapes.of(Radius.sm))
                                            .background(if (e.status.startsWith("已打包")) FieldBg else FieldBg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text("${e.items.size} 条", fontSize = TypeScale.caption, color = Sub)
                                    Icon(
                                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (expanded) "收起" else "展开",
                                        tint = Sub,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (expanded) {
                                Spacer(Modifier.height(6.dp))
                                e.items.forEach { item ->
                                    Row(Modifier.padding(top = 4.dp)) {
                                        Box(
                                            Modifier
                                                .padding(top = 6.dp, end = 7.dp)
                                                .size(4.dp)
                                                .clip(ContShapes.of(Radius.xs))
                                                .background(Primary)
                                        )
                                        Text(
                                            item,
                                            fontSize = TypeScale.sub,
                                            color = Sub2,
                                            lineHeight = 19.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }

            // 常见问题
            SectionTitle("常见问题", trailing = "点一条展开 ›")
            CardBox {
                Column {
                    Changelog.faqs.forEachIndexed { i, qa ->
                        if (i > 0) RowDivider()
                        val open = expandFaq[i] == true
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { expandFaq[i] = !open }
                                .padding(horizontal = 15.dp, vertical = 12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    qa.first,
                                    fontSize = TypeScale.body,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = Sub,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (open) {
                                Spacer(Modifier.height(7.dp))
                                Text(qa.second, fontSize = TypeScale.sub, color = Sub2, lineHeight = 20.sp)
                            }
                        }
                    }
                }
            }

            // 关于与隐私（N29）：无网络权限 / 数据只在本机 / 卸载前先备份 / 目录入口
            SectionTitle("关于与隐私", trailing = "全部在本机 · 不联网")
            CardBox {
                Column {
                    InfoRow(
                        Icons.Rounded.CloudOff,
                        Primary,
                        "没有网络权限",
                        "App 只声明了「存储读取」（Android 9 及以下）与「通知」两项权限，没有 INTERNET，" +
                            "数据没有任何出口，也不可能上传"
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Rounded.PhoneAndroid,
                        Teal,
                        "数据只存在这台手机",
                        "账单、账户、分类、账本都存在本机数据库（SQLite），主题与偏好存在本机 " +
                            "SharedPreferences；没有账号、不用登录、没有云同步"
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Rounded.NotificationsNone,
                        Orange,
                        "提醒也是本地的",
                        "周期提醒由系统闹钟（AlarmManager）在到点时触发，不依赖任何服务器"
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Rounded.Backup,
                        Purple,
                        "卸载前请先导出备份",
                        "卸载 App 会连同本机数据库一起删除，无法找回；换机或卸载前先导出一次完整备份"
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            TipBanner(
                text = "准备卸载或换手机？请先到「设置 → 数据备份与恢复」导出一次完整备份（.bak 文件），再卸载。" +
                    "备份文件可以拷到电脑或另一台手机，用它就能完整恢复。",
                icon = Icons.Rounded.Warning,
                bg = WarnBg,
                fg = WarnFg
            )

            // 本机目录入口：备份与日志写在哪、有多少、怎么打开
            SectionTitle("本机备份 / 日志目录", trailing = "点下面按钮打开")
            CardBox {
                Column {
                    DirRow(
                        Icons.Rounded.Folder,
                        "备份文件",
                        "App 私有 backups/ · 另存一份在「下载/Lumo备份」",
                        backupStat
                    )
                    RowDivider()
                    DirRow(
                        Icons.Rounded.Description,
                        "自检 / 崩溃日志",
                        "「下载/Lumo日志」· App 私有 Lumo日志/",
                        logStat
                    )
                    RowDivider()
                    DirAction("打开系统「下载」目录", Icons.Rounded.FolderOpen) {
                        if (!openDownloadsDir(context)) {
                            vm.toast("这台设备的文件管理器不支持直接打开目录，请手动打开手机「下载」文件夹")
                        }
                    }
                    RowDivider()
                    DirAction("刷新目录内容", Icons.Rounded.Refresh) { dirRev++ }
                    Text(
                        "备份与日志都写在本机：优先写到手机「下载」目录，App 私有目录再留一份兜底；" +
                            "全程不联网、不上传。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)
                    )
                }
            }

            Spacer(Modifier.height(30.dp))
        }
    }
    }
}

@Composable
private fun SmallButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Surface(
        shape = ContShapes.of(Radius.md),
        color = PrimaryBg,
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = Primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(text, fontSize = TypeScale.sub, fontWeight = FontWeight.SemiBold, color = Primary)
        }
    }
}

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    desc: String
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, tint, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
        Spacer(Modifier.width(11.dp))
        Column {
            Text(title, fontSize = TypeScale.body, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(desc, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp)
        }
    }
}

// ---------------- 本机目录概况（N29） ----------------

/** 目录概况：文件数 + 最新一个文件的名字 */
private data class DirStat(val count: Int, val latest: String)

private fun scanDirs(dirs: List<File>): DirStat {
    val files = dirs.flatMap { d -> d.listFiles()?.filter { it.isFile } ?: emptyList() }
        .sortedByDescending { it.lastModified() }
    return DirStat(files.size, files.firstOrNull()?.name ?: "")
}

/** 打开系统文件管理器的「下载」目录；设备上没有能处理目录 URI 的应用时返回 false */
private fun openDownloadsDir(context: Context): Boolean {
    val candidates = listOf(
        Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"),
        Uri.parse("content://com.android.externalstorage.documents/root/primary")
    )
    for (uri in candidates) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "vnd.android.document/directory")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (runCatching { context.startActivity(intent) }.isSuccess) return true
    }
    return false
}

@Composable
private fun DirRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    path: String,
    stat: DirStat
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, Primary, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.body, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(path, fontSize = TypeScale.caption, color = Sub, lineHeight = 16.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                if (stat.count == 0) "App 私有目录暂无文件"
                else "共 ${stat.count} 个文件 · 最新：${stat.latest}",
                fontSize = TypeScale.caption,
                color = Sub2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DirAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Text(text, fontSize = TypeScale.body, color = Primary, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * v2.9.1v1：「收不到提醒？」说明与三个系统设置跳转。
 *
 * 本地提醒走 AlarmManager（不联网、不要额外权限），但国产 ROM 的省电策略会在清理后台时
 * 把闹钟一起清掉；Android 13+ 的通知权限被关掉也不会响。这里把排查步骤和跳转入口放在一起。
 */
@Composable
private fun ReminderHelpDialog(context: Context, onDismiss: () -> Unit) {
    // v2.26.0：优先走玻璃浮层（玻璃边缘会把背后的帮助页吸进去）；没有通道时退回系统 Dialog。
    // 这是纯展示 + 三个跳转按钮，不弹键盘，属于 GlassOverlay 的适用范围。
    val overlay = LocalGlassOverlay.current
    val dismissNow = rememberUpdatedState(onDismiss)

    // v2.37.0：不在主窗口（ModalBottomSheet / Dialog）里时浮层会被盖住，只能走系统 Dialog
    if (overlay != null && inMainWindow()) {
        LaunchedEffect(Unit) {
            overlay.show("reminder_help", onDismiss = { dismissNow.value() }) {
                Text(
                    "收不到提醒？",
                    fontSize = TypeScale.title,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Spacer(Modifier.height(12.dp))
                ReminderHelpBody()
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    GlassButton("电池优化", primary = false, onClick = { openBatterySettings(context) })
                    Spacer(Modifier.width(8.dp))
                    GlassButton("应用信息", primary = false, onClick = { openAppDetails(context) })
                }
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    "通知设置",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        openNotificationSettings(context)
                        dismissNow.value()
                    }
                )
            }
        }
        DisposableEffect(Unit) { onDispose { overlay.dismiss() } }
        return
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text("收不到提醒？", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = { ReminderHelpBody() },
        confirmButton = {
            TextButton(onClick = {
                openNotificationSettings(context)
                onDismiss()
            }) { Text("通知设置", color = Primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { openBatterySettings(context) }) {
                    Text("电池优化", color = Primary)
                }
                TextButton(onClick = { openAppDetails(context) }) {
                    Text("应用信息", color = Primary)
                }
            }
        }
    )
}

/**
 * 排查步骤正文（两条路径共用）。
 * 原实现把 380dp 的 scroll 框套在 AppDialog 的 text 里；浮层这条路由 GlassOverlay 自己限高，
 * 再套一层会出现「滚动套滚动」。这里的 heightIn 只对 AppDialog 那条路有意义。
 */
@Composable
private fun ReminderHelpBody() {
    Column(
        Modifier
            .heightIn(max = 380.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Lumo 的提醒走系统本地闹钟（不联网、不上传）。下面任意一项没开，提醒都可能不响：",
            fontSize = TypeScale.body,
            color = Sub2,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(10.dp))
        listOf(
            "1. 通知权限：Android 13 起需要手动允许，关掉后所有提醒都不显示。",
            "2. 电池优化：把 Lumo 设为「不限制」，否则系统会冻结后台、清掉闹钟。",
            "3. 自启动 / 后台白名单：MIUI、ColorOS、EMUI 等各有开关，在「应用信息 → 权限 / 自启动」里。",
            "4. 打开一次 App 会自动重排提醒——被清掉之后，通常打开一次就恢复了。"
        ).forEach { line ->
            Text(line, fontSize = TypeScale.sub, color = Sub2, lineHeight = 19.sp)
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "按上面的顺序检查一遍，多数情况下就能恢复。",
            fontSize = TypeScale.sub,
            color = Sub,
            lineHeight = 18.sp
        )
    }
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

private fun openBatterySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

private fun openAppDetails(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:" + context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}
