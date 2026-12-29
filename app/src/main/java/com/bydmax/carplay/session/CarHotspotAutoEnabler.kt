package com.bydmax.carplay.session

import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.adb.AdbKeys
import com.shilapi.xcertplay.adb.LocalAdb
import com.shilapi.xcertplay.network.CarHotspotAdbFallback
import com.shilapi.xcertplay.network.CarHotspotStartMain
import com.shilapi.xcertplay.network.CarHotspotStatus
import java.util.concurrent.atomic.AtomicReference

/**
 * Ativação automática do Ponto de Acesso (Wi-Fi Hotspot / SoftAP) do carro via ADB local
 * (`127.0.0.1:5555`) reutilizando os helpers existentes de `:shared` (`LocalAdb`, `AdbKeys`,
 * `CarHotspotAdbFallback` e `CarHotspotStartMain` — incluindo Android 10 / DiLink 3.0).
 *
 * Em segundo plano (conexão automática), nunca abre o diálogo de aprovação ADB (`mayAsk = false`).
 * A aprovação única da chave ocorre somente quando o motorista toca no botão em Configurações.
 */
object CarHotspotAutoEnabler {
    private const val TAG = "CarHotspotAutoEnabler"
    const val DEFAULT_TIMEOUT_MS = 15_000L

    enum class Result(val userMessage: String) {
        ALREADY_ON("Ponto de Acesso já está ativo."),
        ENABLED_VIA_ADB("Ponto de Acesso ativado automaticamente."),
        ADB_NOT_APPROVED("Autorize o acesso local em Configuração para ligar o Ponto de Acesso."),
        ADB_UNREACHABLE("Não foi possível conectar ao serviço local para ligar o Ponto de Acesso."),
        ADB_UNSUPPORTED("Esta central não aceita ligação automática do Ponto de Acesso."),
        FAILED("A central não ativou o Ponto de Acesso."),
        TIMED_OUT("Tempo esgotado aguardando o Ponto de Acesso ligar."),
        CANCELLED("Ativação do Ponto de Acesso cancelada."),
    }

    /** Política pura testável em JVM sem Android framework. */
    enum class Decision { ALREADY_ON, ENABLE_VIA_ADB, SKIP_NOT_APPROVED, SKIP_UNREACHABLE, SKIP_UNSUPPORTED }

    fun decide(hotspotEnabled: Boolean?, adbAccess: LocalAdb.Access): Decision = when {
        hotspotEnabled == true -> Decision.ALREADY_ON
        adbAccess == LocalAdb.Access.READY -> Decision.ENABLE_VIA_ADB
        adbAccess == LocalAdb.Access.NOT_APPROVED -> Decision.SKIP_NOT_APPROVED
        adbAccess == LocalAdb.Access.UNSUPPORTED -> Decision.SKIP_UNSUPPORTED
        else -> Decision.SKIP_UNREACHABLE
    }

    /**
     * Consulta (ou solicita aprovação quando [mayAsk] == true) do ADB local em `127.0.0.1:5555`.
     * Bloqueante — chamar sempre fora da main thread.
     */
    fun checkAdbAccess(context: Context, mayAsk: Boolean): LocalAdb.Access {
        val app = context.applicationContext
        return runCatching {
            LocalAdb(AdbKeys.load(app)).use { adb ->
                adb.connect(mayAsk = mayAsk)
            }
        }.getOrElse { error ->
            Log.w(TAG, "ADB check failed: ${error.javaClass.simpleName}: ${error.message}")
            LocalAdb.Access.UNREACHABLE
        }
    }

    /**
     * Verifica o Ponto de Acesso do carro e, se estiver desligado (ou desconhecido),
     * tenta ligá-lo automaticamente via ADB local (`cmd connectivity/tethering` ou
     * `CarHotspotStartMain` via `app_process` no DiLink 3.0 / Android 10+).
     *
     * Nunca desliga um Ponto de Acesso já ativo e nunca reconfigura SSID/senha do carro.
     */
    fun ensureEnabledIfNeeded(
        context: Context,
        isCancelled: () -> Boolean = { false },
        timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
        log: (String) -> Unit = { Log.i(TAG, it) },
    ): Result {
        val app = context.applicationContext
        val currentState = runCatching { CarHotspotStatus.isEnabled(app) }.getOrNull()
        if (currentState == true) {
            return Result.ALREADY_ON
        }
        if (isCancelled() || Thread.currentThread().isInterrupted) {
            return Result.CANCELLED
        }

        val deadline = System.nanoTime() + timeoutMillis.coerceAtLeast(1_000L) * 1_000_000L
        val clientRef = AtomicReference<LocalAdb?>()
        val accessRef = AtomicReference<LocalAdb.Access?>(null)
        val started = CarHotspotAdbFallback.bounded(
            deadline = deadline,
            cancelled = isCancelled,
            abort = { clientRef.get()?.cancelPendingOperations() },
        ) {
            val adb = LocalAdb(AdbKeys.load(app))
            clientRef.set(adb)
            adb.use {
                if (isCancelled() || Thread.currentThread().isInterrupted || System.nanoTime() >= deadline) {
                    return@bounded false
                }
                val access = adb.connect(mayAsk = false)
                accessRef.set(access)
                val decision = decide(currentState, access)
                log("hotspot auto-enable: state=$currentState adb=$access decision=$decision")
                when (decision) {
                    Decision.ALREADY_ON -> true
                    Decision.ENABLE_VIA_ADB -> {
                        val helper = if (CarHotspotStartMain.supported()) {
                            CarHotspotStartMain.command(app.applicationInfo.sourceDir)
                        } else {
                            null
                        }
                        CarHotspotAdbFallback.start(
                            deadline = deadline,
                            cancelled = isCancelled,
                            state = { CarHotspotStatus.isEnabled(app) },
                            shell = adb::shell,
                            log = log,
                            helper = helper,
                        )
                    }
                    Decision.SKIP_NOT_APPROVED,
                    Decision.SKIP_UNREACHABLE,
                    Decision.SKIP_UNSUPPORTED,
                    -> false
                }
            }
        }

        if (isCancelled() || Thread.currentThread().isInterrupted) return Result.CANCELLED
        if (started) {
            return if (currentState == true) Result.ALREADY_ON else Result.ENABLED_VIA_ADB
        }
        return when (accessRef.get()) {
            LocalAdb.Access.NOT_APPROVED -> Result.ADB_NOT_APPROVED
            LocalAdb.Access.UNSUPPORTED -> Result.ADB_UNSUPPORTED
            LocalAdb.Access.UNREACHABLE, null -> Result.ADB_UNREACHABLE
            LocalAdb.Access.READY -> {
                if (System.nanoTime() >= deadline) Result.TIMED_OUT else Result.FAILED
            }
        }
    }

    /** Texto curto e amigável para status do ADB em Configurações. */
    fun formatAdbAccessLabel(access: LocalAdb.Access?): String = when (access) {
        LocalAdb.Access.READY -> "Acesso local pronto"
        LocalAdb.Access.NOT_APPROVED -> "Aguardando aprovação na central"
        LocalAdb.Access.UNSUPPORTED -> "Não suportado nesta central"
        LocalAdb.Access.UNREACHABLE -> "Serviço local indisponível"
        null -> "Verificando…"
    }
}
