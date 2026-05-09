package pro.roldex.blockchain.model.api

import kotlinx.serialization.Serializable
import pro.roldex.blockchain.model.Block

@Serializable
data class HealthResponse(
    val status: String,
    val nodeId: String
)

@Serializable
data class RegisterVoteResponse(
    val status: String,
    val transactionId: String,
    val transactionHash: String,
    val blockIndex: Long,
    val blockHash: String,
    val confirmations: Int
)

@Serializable
data class VoteResultItemResponse(
    val choiceId: Long,
    val votesCount: Long
)

@Serializable
data class VoteResultsResponse(
    val voteId: Long,
    val totalVotes: Long,
    val results: List<VoteResultItemResponse>
)

@Serializable
data class ChainResponse(
    val blocksCount: Int,
    val chain: List<Block>
)

@Serializable
data class ValidateChainResponse(
    val valid: Boolean,
    val blocksCount: Int,
    val lastHash: String?
)

@Serializable
data class ErrorResponse(
    val status: String,
    val message: String
)
