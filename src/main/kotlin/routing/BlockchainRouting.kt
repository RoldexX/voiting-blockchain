package pro.roldex.blockchain.routing

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pro.roldex.blockchain.model.api.ErrorResponse
import pro.roldex.blockchain.model.api.HealthResponse
import pro.roldex.blockchain.model.api.RegisterVoteRequest
import pro.roldex.blockchain.service.DuplicateVoteException
import pro.roldex.blockchain.service.BlockchainService
import pro.roldex.blockchain.service.RequestValidationException

private val requestJson = Json {
    ignoreUnknownKeys = false
}

fun Application.configureBlockchainRouting(blockchainService: BlockchainService) {
    routing {
        get("/health") {
            call.respond(
                HealthResponse(
                    status = "ok",
                    nodeId = System.getenv("NODE_ID") ?: "node-local"
                )
            )
        }

        get("/blockchain/chain") {
            call.respond(blockchainService.getChainResponse())
        }

        get("/blockchain/validate") {
            call.respond(blockchainService.validateChain())
        }

        post("/blockchain/votes") {
            val request = try {
                val body = call.receiveText().trimStart('\uFEFF')
                if (body.isBlank()) {
                    throw IllegalArgumentException("Request body must not be empty")
                }
                requestJson.decodeFromString<RegisterVoteRequest>(body)
            } catch (exception: ContentTransformationException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = "Invalid request body: " + buildJsonErrorMessage(
                            exception = exception,
                            fallback = "Invalid JSON body for POST /blockchain/votes. Expected fields: voteId, choiceId, userId, createdAt, requestId."
                        )
                    )
                )
                return@post
            } catch (exception: BadRequestException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = "Invalid request body: " + buildJsonErrorMessage(
                            exception = exception,
                            fallback = "Malformed request body for POST /blockchain/votes."
                        )
                    )
                )
                return@post
            } catch (exception: SerializationException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = "Invalid request body: " + buildJsonErrorMessage(
                            exception = exception,
                            fallback = "JSON fields do not match RegisterVoteRequest."
                        )
                    )
                )
                return@post
            } catch (exception: IllegalArgumentException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = "Invalid request body: ${exception.message ?: "Malformed request body for POST /blockchain/votes."}"
                    )
                )
                return@post
            }

            try {
                call.respond(blockchainService.registerVote(request))
            } catch (exception: DuplicateVoteException) {
                call.respond(
                    HttpStatusCode.Conflict,
                    ErrorResponse(
                        status = "REJECTED",
                        message = "Vote already registered for voteId=${exception.voteId}"
                    )
                )
            } catch (exception: RequestValidationException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = exception.message
                    )
                )
            } catch (exception: IllegalArgumentException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = exception.message ?: "Invalid request data for POST /blockchain/votes."
                    )
                )
            } catch (exception: Exception) {
                call.respond(
                    HttpStatusCode.InternalServerError,
                    ErrorResponse(
                        status = "ERROR",
                        message = exception.message ?: "Internal server error"
                    )
                )
            }
        }

        get("/blockchain/votes/{voteId}/results") {
            val voteId = call.parameters["voteId"]?.toLongOrNull()
            if (voteId == null) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        status = "ERROR",
                        message = "Invalid voteId"
                    )
                )
                return@get
            }

            call.respond(blockchainService.getVoteResults(voteId))
        }
    }
}

private fun buildJsonErrorMessage(exception: Throwable, fallback: String): String {
    val detailedMessage = generateSequence(exception) { it.cause }
        .mapNotNull { it.message?.trim() }
        .firstOrNull { it.isNotBlank() }

    return detailedMessage ?: fallback
}
