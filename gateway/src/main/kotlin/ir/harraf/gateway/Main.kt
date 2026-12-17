package ir.harraf.gateway

import io.ktor.client.engine.java.Java
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import org.slf4j.LoggerFactory
import java.io.File
import kotlin.system.exitProcess

fun main() {
    val config = try {
        Config.from(readDotEnv(File(".env")) + System.getenv())
    } catch (e: IllegalArgumentException) {
        System.err.println("Cannot start: ${e.message}. See .env.example.")
        exitProcess(1)
    }
    val provider: TranscriptionProvider = when (config.provider) {
        "avalai" -> AvalAiProvider(config.avalAiKey, config.model, Java.create())
        "fake" -> FakeProvider()
        else -> {
            System.err.println("Cannot start: unknown STT_PROVIDER \"${config.provider}\".")
            exitProcess(1)
        }
    }
    LoggerFactory.getLogger("Gateway").info(
        "provider {}, model {}, testers {}",
        config.provider,
        config.model,
        config.testers.values.joinToString(),
    )
    embeddedServer(Netty, port = config.port, host = config.host) {
        gateway(config, provider, UsageLog(config.usageFile, config.dailySecondsPerUser))
    }.start(wait = true)
}
