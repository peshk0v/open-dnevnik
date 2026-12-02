package ru.mesh.expressive.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import ru.mesh.expressive.R

enum class AppIconOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val aliasClassName: String,
    val iconRes: Int
) {
    DEFAULT(
        id = "DEFAULT",
        title = "Default",
        subtitle = "По умолчанию",
        aliasClassName = "ru.mesh.expressive.MainActivityAliasDefault",
        iconRes = R.mipmap.ic_launcher_default
    ),
    APPLE(
        id = "APPLE",
        title = "Apple",
        subtitle = "Зелёная",
        aliasClassName = "ru.mesh.expressive.MainActivityAliasApple",
        iconRes = R.mipmap.ic_launcher_apple
    ),
    CLASSIC(
        id = "CLASSIC",
        title = "Classic",
        subtitle = "Классическая",
        aliasClassName = "ru.mesh.expressive.MainActivityAliasClassic",
        iconRes = R.mipmap.ic_launcher_classic
    ),
    SAKURA(
        id = "SAKURA",
        title = "Sakura",
        subtitle = "Розовая",
        aliasClassName = "ru.mesh.expressive.MainActivityAliasSakura",
        iconRes = R.mipmap.ic_launcher_sakura
    ),
    TOMATO(
        id = "TOMATO",
        title = "Tomato",
        subtitle = "Красная",
        aliasClassName = "ru.mesh.expressive.MainActivityAliasTomato",
        iconRes = R.mipmap.ic_launcher_tomato
    )
}

object AppIconManager {

    fun getActiveIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        val pkg = context.packageName
        for (option in AppIconOption.entries) {
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, option.aliasClassName))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        return AppIconOption.DEFAULT
    }

    fun setAppIcon(context: Context, target: AppIconOption): Boolean {
        val current = getActiveIcon(context)
        if (current == target) return false

        val pm = context.packageManager
        val pkg = context.packageName

        // Enable target alias first so launcher always sees at least one active LAUNCHER entry
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        for (option in AppIconOption.entries) {
            if (option != target) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, option.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        return true
    }
}
