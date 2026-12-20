package com.tungsten.fcl.activity

import android.os.Bundle
import com.tungsten.fcl.R
import com.tungsten.fcl.fragment.RuntimeFragment
import com.tungsten.fcllibrary.component.FCLActivity

/**
 * 独立的「运行环境」页：从设置页进入，按需下载 JRE 8 / 17 / 25 与 LWJGL 3.3.3 远程运行包。
 */
class RuntimeActivity : FCLActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_runtime)
        com.tungsten.fcl.gclui.GclTheme.applySystemBars(window, this)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment, RuntimeFragment::class.java, null)
                .commitAllowingStateLoss()
        }
    }
}
