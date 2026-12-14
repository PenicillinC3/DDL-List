package com.gammac3.ddlapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gammac3.ddlapp.model.DdlRow
import com.gammac3.ddlapp.ui.SlideEase
import com.gammac3.ddlapp.ui.SlideMs
import com.gammac3.ddlapp.ui.editor.DdlEditorSheet
import com.gammac3.ddlapp.ui.list.DdlListScreen
import com.gammac3.ddlapp.ui.list.DdlListViewModel
import com.gammac3.ddlapp.ui.list.DdlSettingsScreen
import com.gammac3.ddlapp.ui.theme.AppPrefs
import com.gammac3.ddlapp.ui.theme.DdlAppTheme
import com.gammac3.ddlapp.ui.theme.LocalThemeSweep
import com.gammac3.ddlapp.ui.theme.ThemeMode
import com.gammac3.ddlapp.ui.theme.ThemeSweep
import com.gammac3.ddlapp.ui.theme.ThemeSweepHost
import com.gammac3.ddlapp.ui.theme.isDark

class MainActivity : ComponentActivity() {

    override fun onResume() {
        super.onResume()
        // 回前台对表：桌面倒计时为小时/天粒度，重算一次即可保鲜
        com.gammac3.ddlapp.widget.DdlWidgets.refresh(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as DdlApplication
        setContent {
            val scope = rememberCoroutineScope()
            val sweep = remember { ThemeSweep(scope) }
            val mode by AppPrefs.themeMode.collectAsStateWithLifecycle()
            val bars = remember { WindowCompat.getInsetsController(window, window.decorView) }
            val statusDark = (sweep.statusBarSource ?: mode).isDark()
            val navigationDark = (sweep.navigationBarSource ?: mode).isDark()
            SideEffect {
                bars.isAppearanceLightStatusBars = !statusDark
                bars.isAppearanceLightNavigationBars = !navigationDark
            }
            DdlAppTheme(mode) {
                val requestThemeWithSweep: (ThemeMode, Offset) -> Unit = { mode, origin ->
                    // 抓取已经绘制的旧主题。偏好在同一次点击里写入，不等待异步结果。
                    AppPrefs.setThemeMode(mode) { sweep.start(origin, AppPrefs.themeMode.value) }
                }
                CompositionLocalProvider(LocalThemeSweep provides requestThemeWithSweep) {
                    ThemeSweepHost(sweep) {
                        val model = viewModel { DdlListViewModel(app.container.repository) }
                        val state by model.uiState.collectAsStateWithLifecycle()
                        var editing by remember { mutableStateOf<DdlRow?>(null) }
                        var sheetOpen by remember { mutableStateOf(false) }
                        var settingsOpen by rememberSaveable { mutableStateOf(false) }
                        // 行可能在弹窗打开后被系统外改动；派生最新快照，避免完成按钮状态陈旧。
                        val editingFresh = editing?.let { e -> state.rows.firstOrNull { it.id == e.id } } ?: editing
                        // 首页 ↔ 设置整页水平平移：与筛选切换同一条缓动（240ms）。
                        // SaveableStateHolder 让离开的页面保留滚动位置与展开状态。
                        val saveableStates = rememberSaveableStateHolder()
                        BackHandler(enabled = settingsOpen) { settingsOpen = false }
                        AnimatedContent(
                            targetState = settingsOpen,
                            modifier = Modifier.fillMaxSize().clipToBounds(),
                            transitionSpec = {
                                val dir = if (targetState) 1 else -1
                                (slideInHorizontally(tween(SlideMs, easing = SlideEase)) { dir * it } togetherWith
                                    slideOutHorizontally(tween(SlideMs, easing = SlideEase)) { -dir * it })
                            },
                            label = "settingsSlide",
                        ) { open ->
                            saveableStates.SaveableStateProvider(if (open) "settings" else "home") {
                                if (open) {
                                    DdlSettingsScreen(
                                        viewModel = model,
                                        onBack = { settingsOpen = false },
                                    )
                                } else {
                                    DdlListScreen(
                                        viewModel = model,
                                        onEdit = { row -> editing = row; sheetOpen = true },
                                        onOpenSettings = { settingsOpen = true },
                                    )
                                }
                            }
                        }
                        DdlEditorSheet(
                            open = sheetOpen,
                            editing = editingFresh,
                            onDismiss = { sheetOpen = false },
                            onSave = { draft, editingId ->
                                model.save(draft, editingId)
                                sheetOpen = false
                            },
                            onToggleDone = { row -> model.toggleDone(row) },
                            onDelete = { row ->
                                model.delete(row)
                                sheetOpen = false
                            },
                        )
                    }
                }
            }
        }
    }

    companion object { const val EXTRA_OPEN_DDL_ID = "open_ddl_id" }
}

