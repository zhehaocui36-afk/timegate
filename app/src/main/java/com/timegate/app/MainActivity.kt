package com.timegate.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.timegate.app.ui.nav.TimeGateNav
import com.timegate.app.ui.nav.TimeGateRoot

/**
 * Launcher Activity（S04）。
 *
 * 根换成 S10 的导航壳 [TimeGateRoot]（自带 TimeGateTheme 壳 + 引导分流 + 四 Tab + 服务启动）。
 * 「转去专注」时 S09 以 [TimeGateNav.EXTRA_OPEN_FOCUS] extra 拉起本 Activity，经 [onNewIntent] 生效。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TimeGateRoot(
                openFocusOnStart = intent.getBooleanExtra(TimeGateNav.EXTRA_OPEN_FOCUS, false),
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // MainActivity 已在前台时，S09 拉起的「转去专注」会走这里；
        // 重新 setContent 让 openFocusOnStart 生效。
        setContent {
            TimeGateRoot(
                openFocusOnStart = intent.getBooleanExtra(TimeGateNav.EXTRA_OPEN_FOCUS, false),
            )
        }
    }
}
