package com.dendra.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.location.LocationManagerCompat
import com.dendra.app.data.shutdown.FakeShutdownService

/** Consultas de permisos y accesos directos a los ajustes del sistema. */
object Permisos {

    val UBICACION = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    val BLUETOOTH: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else emptyArray()

    val SMS = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)

    val NOTIFICACIONES: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        else emptyArray()

    fun tiene(context: Context, permisos: Array<String>): Boolean =
        permisos.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun ubicacion(context: Context) = tiene(context, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))

    fun ubicacionSiempre(context: Context): Boolean =
        ubicacion(context) && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            tiene(context, arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)))

    fun sinAhorroBateria(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)

    /** ¿Está encendida la ubicación del sistema? Sin ella no hay GPS ni, en algunos equipos, escaneo Bluetooth. */
    fun ubicacionEncendida(context: Context): Boolean = runCatching {
        LocationManagerCompat.isLocationEnabled(
            context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        )
    }.getOrDefault(true)

    fun abrirUbicacion(context: Context) = abrir(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    fun encenderBluetooth(context: Context) {
        if (!abrir(context, Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))) {
            abrir(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    // --- Xiaomi (MIUI / HyperOS) ----------------------------------------------------
    // Estas marcas suman permisos propios que Android no conoce. Sin ellos la app no
    // vuelve tras reiniciar y las pantallas sobre el bloqueo no se abren.

    val esXiaomi: Boolean =
        Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco") || Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** null = no se puede saber. */
    fun autoinicio(context: Context): Boolean? = permisoMiui(context, 10008)

    /** Mostrar pantallas sobre el bloqueo (10020) y abrirlas en segundo plano (10021). */
    fun pantallasMiui(context: Context): Boolean? {
        val bloqueo = permisoMiui(context, 10020) ?: return null
        return bloqueo && permisoMiui(context, 10021) != false
    }

    private fun permisoMiui(context: Context, codigo: Int): Boolean? = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val consulta = AppOpsManager::class.java.getMethod(
            "checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java
        )
        consulta.invoke(ops, codigo, android.os.Process.myUid(), context.packageName) as Int == AppOpsManager.MODE_ALLOWED
    }.getOrNull()

    fun abrirAutoinicio(context: Context) {
        val directo = Intent().setClassName(
            "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"
        )
        if (!abrir(context, directo)) abrirAjustesApp(context)
    }

    fun abrirPermisosMiui(context: Context) {
        val directo = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName)
        if (!abrir(context, directo)) abrirAjustesApp(context)
    }

    fun apagadoFalso(context: Context) = FakeShutdownService.isEnabled(context)

    /** ¿El celular tiene PIN, patrón o huella? (requisito de entrada de la propuesta). */
    fun bloqueoSeguro(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    fun abrirSeguridad(context: Context) = abrir(context, Intent(Settings.ACTION_SECURITY_SETTINGS))

    fun abrirAccesibilidad(context: Context) = abrir(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun abrirAjustesApp(context: Context) = abrir(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )

    @SuppressLint("BatteryLife")
    fun pedirSinAhorro(context: Context) {
        val directo = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")
        )
        if (!abrir(context, directo)) abrir(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun abrir(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
