package pro.roldex.blockchain.model.api

import kotlinx.serialization.Serializable

@Serializable
data class RegisterVoteRequest(
    val voteId: Long,
    val choiceId: Long,
    val userId: Long,
    val createdAt: String,
    val requestId: String
)
