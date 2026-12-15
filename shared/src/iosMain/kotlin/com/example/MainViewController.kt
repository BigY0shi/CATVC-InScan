package com.example

import androidx.compose.ui.window.ComposeUIViewController
import com.example.data.openIosDatabase
import com.example.platform.iosSettingsFactory
import com.example.shop.ShopModel
import com.example.ui.inscan.InScanTheme
import com.example.ui.shell.InScanApp
import kotlinx.coroutines.MainScope
import platform.UIKit.UIViewController

// The whole app, for the iOS app's SwiftUI shell (iosApp/iosApp/iOSApp.swift). One ShopModel for the
// life of the app, like the Android view model.
private val shop: ShopModel by lazy {
    ShopModel(openIosDatabase(), iosSettingsFactory, allowPlainHttp = false, scope = MainScope())
}

fun MainViewController(): UIViewController = ComposeUIViewController {
    InScanTheme { InScanApp(shop) }
}
