package pro.roldex.blockchain

import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.response.*
import io.ktor.http.*
import kotlinx.serialization.SerializationException
import pro.roldex.blockchain.model.api.ErrorResponse
import pro.roldex.blockchain.service.BlockchainService
import pro.roldex.blockchain.service.FileChainStorage
import pro.roldex.blockchain.service.Sha256HashService
import pro.roldex.blockchain.routing.configureBlockchainRouting
import pro.roldex.blockchain.routing.configureInternalRouting

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8091

    embeddedServer(
        CIO,
        port = port,
        host = "0.0.0.0",
        module = Application::module
    ).start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }
    install(StatusPages) {
        exception<ContentTransformationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    status = "ERROR",
                    message = "Invalid request body: ${cause.rootMessage()}"
                )
            )
        }
        exception<SerializationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    status = "ERROR",
                    message = "Invalid request body: ${cause.rootMessage()}"
                )
            )
        }
        exception<BadRequestException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    status = "ERROR",
                    message = "Invalid request body: ${cause.rootMessage()}"
                )
            )
        }
        exception<IllegalArgumentException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    status = "ERROR",
                    message = cause.message ?: "Invalid request data"
                )
            )
        }
        exception<Throwable> { call, cause ->
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(
                    status = "ERROR",
                    message = cause.message ?: "Internal server error"
                )
            )
        }
    }

    val blockchainService = BlockchainService(
        chainStorage = FileChainStorage(),
        hashService = Sha256HashService(),
        nodeId = System.getenv("NODE_ID") ?: "node-local"
    )

    configureBlockchainRouting(blockchainService)
    configureInternalRouting()
}

private fun Throwable.rootMessage(): String =
    generateSequence(this) { it.cause }
        .mapNotNull { it.message?.trim() }
        .firstOrNull { it.isNotBlank() }
        ?: "Malformed JSON"
