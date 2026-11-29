package com.example.gamepadhid.hardware

import android.content.Context
import com.example.gamepadhid.Prefs
import com.example.gamepadhid.shizuku.GameCastClient
import java.util.concurrent.Executors

/**
 * Vibración de los juegos en el Modo Consola. El juego corre en el propio teléfono, así que su vibración ya sale del
 * motor del teléfono, que es el mando: no hay nada que reenviar. Lo que sí se puede hacer, con Shizuku, es dejarla
 * permitida (restablece el permiso VIBRATE de esa app) o silenciarla (`appops set <app> VIBRATE ignore`), por juego.
 */
object GameVibration {

    private val io = Executors.newSingleThreadExecutor()

    /** Aplica el ajuste de [packageName] (el suyo, o el global si no tiene). */
    fun apply(context: Context, packageName: String) {
        val allowed = Prefs.gameVibration(context, packageName)
        io.execute {
            try {
                GameCastClient.service?.setGameVibration(packageName, allowed)
            } catch (e: Throwable) {
                // sin servicio de Shizuku: no se puede cambiar
            }
        }
    }
}
